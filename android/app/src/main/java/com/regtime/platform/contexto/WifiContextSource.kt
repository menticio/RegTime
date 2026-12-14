package com.regtime.platform.contexto

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.util.Log
import com.regtime.AppGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Señal primaria de contexto: la red Wi-Fi conectada (inmediata y barata, RNF-01). Leer el SSID
 * exige permiso de ubicación (y de segundo plano para recibirlo sin la app abierta); sin él llega
 * ilegible y el contexto queda DESCONOCIDO (RN-03).
 */
class WifiContextSource(private val context: Context) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private var registrado = false
  private var ultimo: String? = "\u0000"

  private val callback =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        object : ConnectivityManager.NetworkCallback(FLAG_INCLUDE_LOCATION_INFO) {
          override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) =
              publicar((caps.transportInfo as? WifiInfo)?.ssid)

          override fun onLost(network: Network) = publicar(null)
        }
      } else {
        object : ConnectivityManager.NetworkCallback() {
          @Suppress("DEPRECATION")
          override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) =
              publicar((context.getSystemService(WifiManager::class.java)).connectionInfo?.ssid)

          override fun onLost(network: Network) = publicar(null)
        }
      }

  @Synchronized
  fun iniciar() {
    if (registrado) return
    val cm = context.getSystemService(ConnectivityManager::class.java)
    val request = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
    try {
      cm.registerNetworkCallback(request, callback)
      registrado = true
    } catch (e: RuntimeException) {
      Log.w(TAG, "No se pudo registrar el callback de red: ${e.message}")
    }
  }

  @Synchronized
  private fun publicar(ssid: String?) {
    if (ssid == ultimo) return
    ultimo = ssid
    val ahora = System.currentTimeMillis()
    scope.launch {
      runCatching {
        val graph = AppGraph.get(context)
        graph.contexto.alCambiarWifi(ssid, ahora)
        graph.snapshots.snapshot() // audita la transición al momento
      }.onFailure { Log.e(TAG, "Wi-Fi", it) }
    }
  }

  private companion object {
    const val TAG = "WifiContext"
  }
}
