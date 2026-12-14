package com.regtime.platform.recordatorio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.regtime.MainActivity
import com.regtime.R
import com.regtime.data.db.entities.RespuestaRecordatorio
import com.regtime.data.db.entities.TareaEntity
import com.regtime.data.db.entities.TipoValidacion
import com.regtime.domain.recordatorio.AvisoObligacion
import com.regtime.platform.permissions.PermissionChecker

/** Notificación de CU-06 con respuestas rápidas; las procesa [RecordatorioReceiver]. */
class RecordatorioNotifier(private val context: Context) : AvisoObligacion {

  companion object {
    private const val CANAL = "obligaciones"
    const val EXTRA_TAREA = "tareaId"
    const val EXTRA_RESPUESTA = "respuesta"

    fun idNotificacion(tareaId: String) = 2000 + (tareaId.hashCode() and 0x0FFF)
  }

  override fun mostrar(tarea: TareaEntity) {
    if (!PermissionChecker.notificacionesPermitidas(context)) return
    val nm = context.getSystemService(NotificationManager::class.java)
    nm.createNotificationChannel(
        NotificationChannel(CANAL, "Obligaciones", NotificationManager.IMPORTANCE_DEFAULT).apply {
          description = "Recordatorios de tareas de empresa pendientes"
        })
    val abrir =
        PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
    val b =
        Notification.Builder(context, CANAL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Tienes pendiente: ${tarea.titulo}")
            .setContentText("¿Ya la completaste?")
            .setContentIntent(abrir)
            .setAutoCancel(true)
            .setDeleteIntent(respuesta(tarea.id, RespuestaRecordatorio.IGNORADO))
    if (tarea.tipoValidacion == TipoValidacion.CONFIRMACION) {
      b.addAction(accion("Sí, ya quedó", tarea.id, RespuestaRecordatorio.SI))
    }
    b.addAction(accion("Aún no", tarea.id, RespuestaRecordatorio.AUN_NO))
    if (!tarea.requeridaParaOcio) b.addAction(accion("Posponer", tarea.id, RespuestaRecordatorio.POSPONER))
    nm.notify(idNotificacion(tarea.id), b.build())
  }

  private fun accion(texto: String, tareaId: String, r: RespuestaRecordatorio) =
      Notification.Action.Builder(null, texto, respuesta(tareaId, r)).build()

  private fun respuesta(tareaId: String, r: RespuestaRecordatorio): PendingIntent =
      PendingIntent.getBroadcast(
          context,
          idNotificacion(tareaId) * 8 + r.ordinal,
          Intent(context, RecordatorioReceiver::class.java).putExtra(EXTRA_TAREA, tareaId).putExtra(EXTRA_RESPUESTA, r.name),
          PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
}
