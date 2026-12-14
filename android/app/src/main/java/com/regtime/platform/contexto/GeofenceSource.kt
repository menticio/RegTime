package com.regtime.platform.contexto

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingEvent
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import com.regtime.AppGraph
import com.regtime.platform.permissions.PermissionChecker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Señal secundaria de contexto: geocercas de Play Services (pueden tardar minutos). Se registran
 * al iniciar el proceso, al guardar zonas, tras el arranque y en cada health-check (RNF-05).
 */
object GeofenceSource {
  private const val TAG = "Geofence"

  private fun pendingIntent(ctx: Context): PendingIntent =
      PendingIntent.getBroadcast(
          ctx,
          0,
          Intent(ctx, GeofenceReceiver::class.java),
          // Play Services rellena el intent con el evento: debe ser mutable.
          PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)

  @SuppressLint("MissingPermission") // Comprobado con PermissionChecker.
  suspend fun registrar(ctx: Context) {
    val cliente = LocationServices.getGeofencingClient(ctx)
    val pi = pendingIntent(ctx)
    cliente.removeGeofences(pi)
    if (!PermissionChecker.ubicacionPrecisa(ctx) || !PermissionChecker.ubicacionSegundoPlano(ctx)) return
    val geocercas =
        AppGraph.get(ctx).db.zonas().activas().mapNotNull { z ->
          val lat = z.latitud ?: return@mapNotNull null
          val lon = z.longitud ?: return@mapNotNull null
          Geofence.Builder()
              .setRequestId(z.id)
              .setCircularRegion(lat, lon, z.radioMetros.toFloat())
              .setExpirationDuration(Geofence.NEVER_EXPIRE)
              .setTransitionTypes(Geofence.GEOFENCE_TRANSITION_ENTER or Geofence.GEOFENCE_TRANSITION_EXIT)
              .build()
        }
    if (geocercas.isEmpty()) return
    val request =
        GeofencingRequest.Builder()
            // Estado inicial: dentro (ENTER) o fuera (EXIT), para corregir señales restauradas.
            .setInitialTrigger(GeofencingRequest.INITIAL_TRIGGER_ENTER or GeofencingRequest.INITIAL_TRIGGER_EXIT)
            .addGeofences(geocercas)
            .build()
    try {
      cliente.addGeofences(request, pi).addOnFailureListener { Log.w(TAG, "No se registraron geocercas: ${it.message}") }
    } catch (e: SecurityException) {
      Log.w(TAG, "Sin permiso de ubicación: ${e.message}")
    }
  }
}

class GeofenceReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val evento = GeofencingEvent.fromIntent(intent) ?: return
    if (evento.hasError()) {
      Log.w("Geofence", "Error de geocerca: ${evento.errorCode}")
      return
    }
    val dentro =
        when (evento.geofenceTransition) {
          Geofence.GEOFENCE_TRANSITION_ENTER -> true
          Geofence.GEOFENCE_TRANSITION_EXIT -> false
          else -> return
        }
    val zonas = evento.triggeringGeofences?.map { it.requestId } ?: return
    val ahora = System.currentTimeMillis()
    val pendiente = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
      try {
        val graph = AppGraph.get(context)
        zonas.forEach { graph.contexto.alCambiarGeocerca(it, dentro, ahora) }
        graph.snapshots.snapshot()
      } catch (e: Exception) {
        Log.e("Geofence", "Transición", e)
      } finally {
        pendiente.finish()
      }
    }
  }
}
