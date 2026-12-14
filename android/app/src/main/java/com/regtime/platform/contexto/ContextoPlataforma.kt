package com.regtime.platform.contexto

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Arranque de las señales de contexto (Wi-Fi + geocercas). Idempotente. */
object ContextoPlataforma {
  @Volatile private var wifi: WifiContextSource? = null
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  fun iniciar(context: Context) {
    val app = context.applicationContext
    synchronized(this) { wifi ?: WifiContextSource(app).also { wifi = it } }.iniciar()
    reregistrarGeocercas(app)
  }

  fun reregistrarGeocercas(context: Context) {
    val app = context.applicationContext
    scope.launch { runCatching { GeofenceSource.registrar(app) }.onFailure { Log.w("Contexto", "Geocercas", it) } }
  }
}

/** RNF-05: las geocercas no sobreviven al reinicio del teléfono; se registran de nuevo. */
class BootReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
      ContextoPlataforma.iniciar(context)
    }
  }
}
