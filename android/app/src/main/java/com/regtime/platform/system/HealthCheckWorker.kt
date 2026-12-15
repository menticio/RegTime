package com.regtime.platform.system

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.regtime.AppGraph
import com.regtime.R
import com.regtime.data.db.entities.TipoEvento
import com.regtime.platform.contexto.ContextoPlataforma
import com.regtime.platform.permissions.PermissionChecker
import java.util.concurrent.TimeUnit

/**
 * Health-check cada 15 min (ADR-006, CU-12 FA-01, RN-11): si el servicio de accesibilidad se
 * desactiva, registra MANIPULACION (una vez por transición) y avisa con una notificación fija.
 * También materializa las tareas vencidas y cierra los días lógicos terminados.
 */
class HealthCheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

  companion object {
    private const val NOMBRE = "regtime-health-check"
    private const val CANAL = "proteccion"
    private const val NOTIFICACION_ID = 1001
    private const val PREFS = "regtime_health"
    private const val KEY_ULTIMO_OK = "accesibilidad_ok"

    fun programar(context: Context) {
      WorkManager.getInstance(context)
          .enqueueUniquePeriodicWork(
              NOMBRE,
              ExistingPeriodicWorkPolicy.KEEP,
              PeriodicWorkRequestBuilder<HealthCheckWorker>(15, TimeUnit.MINUTES).build())
    }
  }

  override suspend fun doWork(): Result {
    val ctx = applicationContext
    val ok = PermissionChecker.accesibilidadHabilitada(ctx)
    val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    val anterior = prefs.getBoolean(KEY_ULTIMO_OK, false)
    val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    if (ok) {
      nm.cancel(NOTIFICACION_ID)
    } else {
      if (anterior) {
        val graph = AppGraph.get(ctx)
        val dia = graph.snapshots.resolverDia()
        graph.snapshots.auditar(
            dia.ahora, dia.fecha, TipoEvento.MANIPULACION, "permiso", "accesibilidad", "HABILITADO", "DESHABILITADO", "health-check")
      }
      avisar(ctx, nm)
    }
    prefs.edit().putBoolean(KEY_ULTIMO_OK, ok).apply()
    // Deja VENCIDA y auditada cualquier tarea que superó su hora límite (el motor ya lo deriva).
    runCatching { AppGraph.get(ctx).dia.materializarVencidas() }
    // Fase 5: cierra en resumen_jornada los días lógicos terminados.
    runCatching { AppGraph.get(ctx).resumenes.cerrarDiasPendientes() }
    // RNF-05: geocercas siempre registradas (p. ej. tras cambiar los proveedores de ubicación).
    ContextoPlataforma.iniciar(ctx)
    return Result.success()
  }

  private fun avisar(ctx: Context, nm: NotificationManager) {
    if (!PermissionChecker.notificacionesPermitidas(ctx)) return
    nm.createNotificationChannel(
        NotificationChannel(CANAL, "Protección", NotificationManager.IMPORTANCE_HIGH).apply {
          description = "Avisos cuando la protección de RegTime está desactivada"
        })
    val abrirAjustes =
        PendingIntent.getActivity(
            ctx,
            0,
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE)
    val notificacion =
        android.app.Notification.Builder(ctx, CANAL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Protección desactivada")
            .setContentText("El servicio de accesibilidad de RegTime está apagado. Mañana empezará en modo estricto.")
            .setContentIntent(abrirAjustes)
            .setOngoing(true)
            .build()
    nm.notify(NOTIFICACION_ID, notificacion)
  }
}
