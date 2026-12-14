package com.regtime.platform.focus

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import com.regtime.AppGraph
import com.regtime.MainActivity
import com.regtime.R
import com.regtime.data.db.entities.EstadoSesion
import com.regtime.domain.focus.FocusVista
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Solo muestra el cronómetro y deja latidos (Documentation/06 §1). El tiempo vive en la base: si
 * este servicio muere no se pierde nada, y la sesión se reconcilia al volver.
 */
class FocusForegroundService : Service() {

  companion object {
    private const val TAG = "FocusService"
    private const val CANAL = "focus"
    private const val NOTIFICACION_ID = 1002
    private const val TICK_MS = 15_000L

    /** Arranca o refresca la notificación. Desde segundo plano Android puede negarlo: se ignora. */
    fun sincronizar(context: Context) {
      try {
        context.startForegroundService(Intent(context, FocusForegroundService::class.java))
      } catch (e: IllegalStateException) {
        Log.w(TAG, "No se pudo iniciar el servicio de foco: ${e.message}")
      }
    }
  }

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private var bucle: Job? = null

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    // startForeground debe llamarse ya: primero con un texto provisional.
    mostrar(construir(null))
    bucle?.cancel()
    bucle =
        scope.launch {
          val focus = AppGraph.get(applicationContext).focus
          while (isActive) {
            val vista =
                try {
                  focus.tick()
                } catch (e: Exception) {
                  Log.e(TAG, "tick", e)
                  null
                }
            if (vista == null) {
              stopForeground(STOP_FOREGROUND_REMOVE)
              stopSelf()
              return@launch
            }
            mostrar(construir(vista))
            delay(TICK_MS)
          }
        }
    return START_STICKY
  }

  override fun onDestroy() {
    scope.cancel()
    super.onDestroy()
  }

  private fun mostrar(n: Notification) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      startForeground(NOTIFICACION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
    } else {
      startForeground(NOTIFICACION_ID, n)
    }
  }

  private fun construir(v: FocusVista?): Notification {
    val nm = getSystemService(NotificationManager::class.java)
    nm.createNotificationChannel(
        NotificationChannel(CANAL, "Focus Timer", NotificationManager.IMPORTANCE_LOW).apply {
          description = "Cronómetro de la sesión de foco en curso"
        })
    val abrir =
        PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE)
    val b =
        Notification.Builder(this, CANAL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentIntent(abrir)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_PROGRESS)
    if (v == null) return b.setContentTitle("Focus Timer").build()

    val minutos = v.segundosValidos / 60
    val requeridos = v.segundosRequeridos / 60
    val (titulo, corriendo) =
        when {
          v.sesion.estado == EstadoSesion.LISTA_PARA_CIERRE -> "Tiempo cumplido: cierra con una nota" to false
          v.sesion.estado == EstadoSesion.PAUSADA_POR_APP -> "Pausada: abriste una app no permitida" to false
          v.enPausa -> "En pausa" to false
          else -> "Enfocado" to true
        }
    b.setContentTitle("$titulo · ${v.tarea.titulo}")
        .setContentText("$minutos de $requeridos min válidos")
        .setProgress(requeridos.toInt().coerceAtLeast(1), minutos.toInt().coerceAtMost(requeridos.toInt()), false)
    if (corriendo) {
      // El cronómetro del sistema avanza solo entre ticks.
      b.setUsesChronometer(true).setShowWhen(true).setWhen(System.currentTimeMillis() - v.segundosValidos * 1000)
    }
    return b.build()
  }
}
