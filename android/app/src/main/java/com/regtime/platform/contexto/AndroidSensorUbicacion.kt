package com.regtime.platform.contexto

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import com.regtime.domain.contexto.ContextTracker
import com.regtime.domain.contexto.Lectura
import com.regtime.domain.contexto.SensorUbicacion
import com.regtime.domain.dia.ReglaException
import com.regtime.platform.permissions.PermissionChecker
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/** Lectura puntual de ubicación con LocationManager (sin Play Services) y el SSID del tracker. */
class AndroidSensorUbicacion(private val context: Context, private val tracker: ContextTracker) : SensorUbicacion {
  private val executor = Executors.newSingleThreadExecutor()

  override suspend fun ssid(): String? = tracker.ssidActual()

  @SuppressLint("MissingPermission") // Comprobado con PermissionChecker.
  override suspend fun lectura(timeoutMs: Long): Lectura? {
    if (!PermissionChecker.ubicacionPrecisa(context)) {
      throw ReglaException(ReglaException.PERMISO, "Concede el permiso de ubicación precisa en Permisos")
    }
    val lm = context.getSystemService(LocationManager::class.java)
    val proveedor =
        when {
          Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && lm.hasProvider(LocationManager.FUSED_PROVIDER) ->
              LocationManager.FUSED_PROVIDER
          lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
          lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
          else -> return null
        }
    val loc =
        withTimeoutOrNull(timeoutMs) {
          suspendCancellableCoroutine<Location?> { cont ->
            val cancelar = CancellationSignal()
            cont.invokeOnCancellation { cancelar.cancel() }
            lm.getCurrentLocation(proveedor, cancelar, executor) { cont.resume(it) }
          }
        } ?: return null
    val simulada =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) loc.isMock
        else @Suppress("DEPRECATION") loc.isFromMockProvider
    return Lectura(loc.latitude, loc.longitude, if (loc.hasAccuracy()) loc.accuracy else Float.MAX_VALUE, simulada)
  }
}
