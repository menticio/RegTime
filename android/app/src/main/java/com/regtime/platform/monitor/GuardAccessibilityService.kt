package com.regtime.platform.monitor

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import com.regtime.data.db.AppDatabase
import com.regtime.data.repo.DaySnapshotRepository
import com.regtime.domain.access.AccessPolicy
import com.regtime.domain.gatekeeper.Accion
import com.regtime.platform.block.BlockActivity
import com.regtime.platform.diagnostics.SpikeStore
import com.regtime.platform.time.AndroidClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Único detector de app en primer plano (ADR-006). Cada cambio de app pasa por
 * AccessPolicy → GatekeeperEngine; aquí solo se ejecutan los efectos visuales.
 *
 * Limitación conocida (Fase 1): si una concesión vence mientras la app sigue abierta, el bloqueo
 * llega en el siguiente cambio de app. La reevaluación periódica entra con la Fase 2.
 */
class GuardAccessibilityService : AccessibilityService() {

  private companion object {
    const val TAG = "GuardService"
  }

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private lateinit var policy: AccessPolicy
  private lateinit var listaDura: HardAllowlist
  private var paqueteActual: String? = null
  private var evaluacion: Job? = null

  override fun onServiceConnected() {
    super.onServiceConnected()
    listaDura = HardAllowlist(this)
    val db = AppDatabase.get(this)
    val repo = DaySnapshotRepository(db, AndroidClock(this)) { listaDura.get() }
    policy = AccessPolicy(db, repo)
    scope.launch(Dispatchers.IO) { repo.asegurarPerfilPorDefecto() }
    SpikeStore.setServiceConnected(this, true)
    SpikeStore.append(this, SpikeStore.TYPE_SERVICE_CONNECTED)
  }

  override fun onAccessibilityEvent(event: AccessibilityEvent?) {
    if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
    if (!::policy.isInitialized) return
    val pkg = event.packageName?.toString() ?: return
    // Solo se evalúa cuando cambia la app en primer plano (no por cada diálogo de la misma app).
    if (pkg == paqueteActual) return
    paqueteActual = pkg
    if (pkg == packageName) return

    // event.eventTime usa la misma base que uptimeMillis: sirve para medir la latencia completa.
    val eventUptime = event.eventTime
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
              performGlobalAction(GLOBAL_ACTION_HOME)
              startActivity(
                  BlockActivity.intent(
                      this@GuardAccessibilityService, pkg, eventUptime, decision.motivos, decision.tareasPendientes.size))
            }
            Accion.PERMITIR, Accion.PERMITIR_CON_CONCESION_DIRECTA -> Unit
          }
        }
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
    scope.cancel()
    SpikeStore.setServiceConnected(this, false)
    SpikeStore.append(this, SpikeStore.TYPE_SERVICE_DESTROYED)
    super.onDestroy()
  }
}
