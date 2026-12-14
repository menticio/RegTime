package com.regtime.bridge

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.text.TextUtils
import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.Promise
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.ReadableArray
import com.facebook.react.bridge.ReadableMap
import com.facebook.react.module.annotations.ReactModule
import com.regtime.AppGraph
import com.regtime.bridge.specs.NativeGuardModuleSpec
import com.regtime.core.id.Uuid7
import com.regtime.domain.dia.ReglaException
import com.regtime.domain.gatekeeper.CategoriaApp
import com.regtime.platform.diagnostics.SpikeStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Puente RN → Kotlin. Contrato: src/native/NativeGuardModule.ts.
 * Solo traduce tipos y errores; la lógica vive en DiaService / AccessPolicy.
 */
@ReactModule(name = GuardModule.NAME)
class GuardModule(private val reactContext: ReactApplicationContext) :
    NativeGuardModuleSpec(reactContext) {

  companion object {
    const val NAME = "GuardModule"
    /** Nombre de clase del servicio; como string para no acoplar el puente a la plataforma. */
    const val ACCESSIBILITY_SERVICE_CLASS = "com.regtime.platform.monitor.GuardAccessibilityService"
  }

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val graph by lazy { AppGraph.get(reactContext) }

  override fun getName(): String = NAME

  override fun invalidate() {
    scope.cancel()
    super.invalidate()
  }

  /** Ejecuta en IO y traduce ReglaException a su código; cualquier otro error es E_INTERNO. */
  private fun run(promise: Promise, block: suspend () -> Any?) {
    scope.launch {
      try {
        promise.resolve(block())
      } catch (e: ReglaException) {
        promise.reject(e.code, e.message, e)
      } catch (e: Exception) {
        promise.reject("E_INTERNO", e.message ?: e.javaClass.simpleName, e)
      }
    }
  }

  override fun ping(): String = "pong"

  // ---------- Estado y permisos ----------

  override fun getEstadoDia(promise: Promise) = run(promise) { Mappers.estadoDia(graph.dia.estadoDia()) }

  override fun getPermisos(promise: Promise) =
      run(promise) {
        val ctx = reactContext.applicationContext
        val power = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
        Arguments.createMap().apply {
          putBoolean("accessibilityEnabled", isAccessibilityServiceEnabled(ctx))
          putBoolean("serviceConnected", SpikeStore.isServiceConnected(ctx))
          putDouble("serviceConnectedAt", SpikeStore.serviceConnectedAt(ctx).toDouble())
          putBoolean("ignoringBatteryOptimizations", power.isIgnoringBatteryOptimizations(ctx.packageName))
          putInt("sdkInt", Build.VERSION.SDK_INT)
          putString("manufacturer", Build.MANUFACTURER)
          putString("model", Build.MODEL)
        }
      }

  override fun openAccessibilitySettings() = startSettings(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))

  override fun openAppDetailsSettings() =
      startSettings(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${reactContext.packageName}")))

  @SuppressLint("BatteryLife") // App personal por sideload (ADR-006): la exención es intencional.
  override fun requestIgnoreBatteryOptimizations() =
      startSettings(
          Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${reactContext.packageName}")))

  // ---------- Apps ----------

  override fun listarAppsInstaladas(promise: Promise) =
      run(promise) {
        val pm = reactContext.packageManager
        val categorias = graph.dia.appsClasificadas().associate { it.packageName to it.categoria.name }
        val dura = graph.listaDura.get()
        val arr = Arguments.createArray()
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .filter { (pkg, _) -> pkg !in dura }
            .distinctBy { it.first }
            .sortedBy { it.second.lowercase() }
            .forEach { (pkg, label) ->
              arr.pushMap(Arguments.createMap().apply {
                putString("packageName", pkg)
                putString("label", label)
                putString("categoria", categorias[pkg] ?: "")
              })
            }
        arr
      }

  override fun clasificarApps(apps: ReadableArray, promise: Promise) =
      run(promise) {
        val lista =
            (0 until apps.size()).map { i ->
              val m = apps.getMap(i) ?: throw ReglaException.validacion("App vacía")
              Triple(
                  m.getString("packageName").orEmpty(),
                  m.getString("label").orEmpty(),
                  Mappers.enumDe<CategoriaApp>(m.getString("categoria"), "Categoría"))
            }
        graph.dia.clasificarApps(lista)
        null
      }

  // ---------- Perfiles ----------

  override fun listarPerfiles(promise: Promise) =
      run(promise) { Arguments.createArray().apply { graph.dia.perfiles().forEach { pushMap(Mappers.perfil(it)) } } }

  override fun guardarPerfil(perfil: ReadableMap, promise: Promise) =
      run(promise) { Mappers.perfil(graph.dia.guardarPerfil(Mappers.perfil(perfil) { Uuid7.generate() })) }

  // ---------- Rutina ----------

  override fun getPasosRutina(promise: Promise) =
      run(promise) { Arguments.createArray().apply { graph.dia.pasosDeHoy().forEach { pushMap(Mappers.paso(it)) } } }

  override fun guardarPasosRutina(pasos: ReadableArray, promise: Promise) =
      run(promise) {
        graph.dia.guardarPasosRutina((0 until pasos.size()).mapNotNull { pasos.getMap(it) }.map(Mappers::pasoNuevo))
        null
      }

  override fun iniciarPasoRutina(pasoId: String, promise: Promise) =
      run(promise) {
        graph.dia.iniciarPaso(pasoId)
        null
      }

  override fun completarPasoRutina(pasoId: String, alternativaTecnica: String, promise: Promise) =
      run(promise) { graph.dia.completarPaso(pasoId, alternativaTecnica.takeIf { it.isNotEmpty() }).name }

  // ---------- Check-in y tareas ----------

  override fun registrarCheckin(tareas: ReadableArray, promise: Promise) =
      run(promise) {
        graph.dia.registrarCheckin((0 until tareas.size()).mapNotNull { tareas.getMap(it) }.map(Mappers::tareaNueva)).toString()
      }

  override fun getTareasHoy(promise: Promise) =
      run(promise) { Arguments.createArray().apply { graph.dia.tareasDeHoy().forEach { pushMap(Mappers.tarea(it)) } } }

  override fun confirmarTarea(tareaId: String, nota: String, promise: Promise) =
      run(promise) { graph.dia.confirmarTarea(tareaId, nota).name }

  // ---------- Diagnóstico ----------

  override fun getSpikeLog(limit: Double, promise: Promise) =
      run(promise) {
        Arguments.createArray().apply {
          SpikeStore.read(reactContext, limit.toInt()).forEach { e ->
            pushMap(Arguments.createMap().apply {
              putDouble("at", e.at.toDouble())
              putString("type", e.type)
              putString("packageName", e.packageName)
              putDouble("latencyMs", e.latencyMs.toDouble())
            })
          }
        }
      }

  override fun clearSpikeLog() = SpikeStore.clear(reactContext)

  private fun startSettings(intent: Intent) {
    reactContext.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
  }

  private fun isAccessibilityServiceEnabled(ctx: Context): Boolean {
    val expected = ComponentName(ctx.packageName, ACCESSIBILITY_SERVICE_CLASS)
    val enabled = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
    val splitter = TextUtils.SimpleStringSplitter(':').apply { setString(enabled) }
    return splitter.any { ComponentName.unflattenFromString(it) == expected }
  }
}
