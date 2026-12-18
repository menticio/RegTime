package com.regtime.platform.monitor

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import com.regtime.AppGraph
import com.regtime.domain.access.AccessPolicy
import com.regtime.domain.gatekeeper.Accion
import com.regtime.platform.block.BlockActivity
import com.regtime.platform.diagnostics.SpikeStore
import com.regtime.platform.focus.FocusForegroundService
import com.regtime.platform.visual.VisualGuard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Único detector de app en primer plano (ADR-006). Cada cambio de app pasa por
 * AccessPolicy → GatekeeperEngine; aquí solo se ejecutan los efectos visuales.
 *
 * Además de cada cambio de app, la app en primer plano se reevalúa cada minuto: así una ventana que
 * se cierra, una obligación que vence o el check-in requerido bloquean aunque no se cambie de app.
 * En las apps de riesgo visual, VisualGuard escanea la pantalla y registra strikes (Fase 6).
 */
class GuardAccessibilityService : AccessibilityService() {

  private companion object {
    const val TAG = "GuardService"
    const val REEVALUAR_MS = 60_000L
  }

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private lateinit var policy: AccessPolicy
  private var paqueteActual: String? = null
  private var evaluacion: Job? = null
  private var reevaluacion: Job? = null
  private var visual: VisualGuard? = null

  override fun onServiceConnected() {
    super.onServiceConnected()
    val graph = AppGraph.get(this)
    policy = graph.accessPolicy
    visual?.cerrar()
    visual = VisualGuard(this, scope, graph.clasificadorVisual, graph.ajustesVisuales, ::alDetectarContenido)
    scope.launch(Dispatchers.IO) { graph.snapshots.asegurarPerfilPorDefecto() }
    SpikeStore.setServiceConnected(this, true)
    SpikeStore.append(this, SpikeStore.TYPE_SERVICE_CONNECTED)
    reevaluacion?.cancel()
    reevaluacion =
        scope.launch {
          while (isActive) {
            delay(REEVALUAR_MS)
            val pkg = paqueteActual ?: continue
            if (pkg != packageName) evaluar(pkg, SystemClock.uptimeMillis())
          }
        }
  }

  override fun onAccessibilityEvent(event: AccessibilityEvent?) {
    if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
    if (!::policy.isInitialized) return
    val pkg = event.packageName?.toString() ?: return
    // Solo se evalúa cuando cambia la app en primer plano (no por cada diálogo de la misma app).
    if (pkg == paqueteActual) return
    paqueteActual = pkg
    visual?.detener()
    if (pkg == packageName) {
      // La propia app está en la lista dura: no se evalúa, pero reanuda una sesión pausada por app.
      scope.launch(Dispatchers.IO) { runCatching { AppGraph.get(this@GuardAccessibilityService).focus.alVolverAPermitida() } }
      return
    }

    // event.eventTime usa la misma base que uptimeMillis: sirve para medir la latencia completa.
    evaluar(pkg, event.eventTime)
  }

  private fun evaluar(pkg: String, eventUptime: Long) {
    evaluacion?.cancel()
    evaluacion =
        scope.launch {
          val decision =
              try {
                withContext(Dispatchers.IO) { policy.decidir(pkg) }
              } catch (e: Exception) {
                // RN-06: un fallo técnico no bloquea; se registra y se permite.
                Log.e(TAG, "Fallo evaluando $pkg", e)
                return@launch
              }
          if (paqueteActual != pkg) return@launch
          when (decision.accion) {
            Accion.BLOQUEAR, Accion.PAUSAR_FOCUS_Y_BLOQUEAR, Accion.PEDIR_RETO -> {
              visual?.detener()
              if (decision.accion == Accion.PAUSAR_FOCUS_Y_BLOQUEAR) {
                FocusForegroundService.sincronizar(this@GuardAccessibilityService)
              }
              // Sin GLOBAL_ACTION_HOME: el sistema lo ejecuta después de este startActivity y el
              // launcher tapaba la pantalla de bloqueo. BlockActivity ya cubre la app y «atrás» va a inicio.
              startActivity(
                  BlockActivity.intent(
                      this@GuardAccessibilityService,
                      pkg,
                      eventUptime,
                      decision.motivos,
                      decision.tareasPendientes.size,
                      decision.bloqueadoHastaMs ?: -1L))
            }
            Accion.PERMITIR, Accion.PERMITIR_CON_CONCESION_DIRECTA -> {
              // CU-09: solo se escanean las apps marcadas como de riesgo visual.
              val riesgo = withContext(Dispatchers.IO) { runCatching { AppGraph.get(this@GuardAccessibilityService).db.apps().riesgoVisual() }.getOrDefault(emptyList()) }
              if (paqueteActual == pkg && pkg in riesgo) visual?.vigilar(pkg) else visual?.detener()
            }
          }
        }
  }

  /** CU-09 paso 2: expulsar primero (HOME ≤ 1 s), luego registrar el strike y avisar. */
  private suspend fun alDetectarContenido(pkg: String, puntuacion: Float) {
    performGlobalAction(GLOBAL_ACTION_HOME)
    val strike =
        try {
          withContext(Dispatchers.IO) { AppGraph.get(this@GuardAccessibilityService).strikes.registrar(pkg, puntuacion.toDouble()) }
        } catch (e: Exception) {
          Log.e(TAG, "No se pudo registrar el strike", e)
          return
        }
    startActivity(BlockActivity.strike(this, pkg, strike))
  }

  override fun onInterrupt() {
    SpikeStore.append(this, SpikeStore.TYPE_SERVICE_INTERRUPTED)
  }

  override fun onUnbind(intent: Intent?): Boolean {
    SpikeStore.setServiceConnected(this, false)
    SpikeStore.append(this, SpikeStore.TYPE_SERVICE_UNBOUND)
    return super.onUnbind(intent)
  }

  override fun onDestroy() {
    visual?.cerrar()
    scope.cancel()
    SpikeStore.setServiceConnected(this, false)
    SpikeStore.append(this, SpikeStore.TYPE_SERVICE_DESTROYED)
    super.onDestroy()
  }
}
