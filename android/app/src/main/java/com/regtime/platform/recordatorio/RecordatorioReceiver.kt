package com.regtime.platform.recordatorio

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.Toast
import com.regtime.AppGraph
import com.regtime.data.db.entities.RespuestaRecordatorio
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Respuestas rápidas de la notificación de CU-06. */
class RecordatorioReceiver : BroadcastReceiver() {

  override fun onReceive(context: Context, intent: Intent) {
    val tareaId = intent.getStringExtra(RecordatorioNotifier.EXTRA_TAREA) ?: return
    val respuesta =
        intent.getStringExtra(RecordatorioNotifier.EXTRA_RESPUESTA)?.let { runCatching { RespuestaRecordatorio.valueOf(it) }.getOrNull() }
            ?: return
    context.getSystemService(NotificationManager::class.java).cancel(RecordatorioNotifier.idNotificacion(tareaId))
    val pendiente = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
      try {
        AppGraph.get(context).recordatorios.responder(tareaId, respuesta)
      } catch (e: Exception) {
        Log.w("Recordatorio", "Respuesta $respuesta rechazada: ${e.message}")
        withContext(Dispatchers.Main) { Toast.makeText(context, e.message, Toast.LENGTH_LONG).show() }
      } finally {
        pendiente.finish()
      }
    }
  }
}
