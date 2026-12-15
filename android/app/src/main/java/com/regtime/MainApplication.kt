package com.regtime

import android.app.Application
import com.facebook.react.PackageList
import com.facebook.react.ReactApplication
import com.facebook.react.ReactHost
import com.facebook.react.ReactNativeApplicationEntryPoint.loadReactNative
import com.facebook.react.defaults.DefaultReactHost.getDefaultReactHost
import com.regtime.bridge.GuardPackage
import com.regtime.platform.contexto.ContextoPlataforma
import com.regtime.platform.focus.FocusForegroundService
import com.regtime.platform.sync.SyncWorker
import com.regtime.platform.system.HealthCheckWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class MainApplication : Application(), ReactApplication {

  override val reactHost: ReactHost by lazy {
    getDefaultReactHost(
      context = applicationContext,
      packageList =
        PackageList(this).packages.apply {
          add(GuardPackage())
        },
    )
  }

  override fun onCreate() {
    super.onCreate()
    loadReactNative(this)
    HealthCheckWorker.programar(this)
    SyncWorker.programar(this)
    restaurarFocus()
    ContextoPlataforma.iniciar(this)
    importarRetos()
  }

  /** Fusiona el banco semilla de inglés (los términos nuevos de una actualización se agregan). */
  private fun importarRetos() {
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      runCatching { AppGraph.get(this@MainApplication).retos.importarSemilla() }
    }
  }

  /** CU-04 FA-02: si el proceso murió con una sesión viva, se reconcilia y vuelve la notificación. */
  private fun restaurarFocus() {
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      if (AppGraph.get(this@MainApplication).focus.vista() != null) {
        FocusForegroundService.sincronizar(this@MainApplication)
      }
    }
  }
}
