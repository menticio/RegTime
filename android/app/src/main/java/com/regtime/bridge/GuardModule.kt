package com.regtime.bridge

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.Promise
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.ReadableArray
import com.facebook.react.bridge.ReadableMap
import com.facebook.react.module.annotations.ReactModule
import com.regtime.AppGraph
import com.regtime.bridge.specs.NativeGuardModuleSpec
import com.regtime.core.id.Uuid7
import com.regtime.data.db.entities.ModalidadReto
import com.regtime.data.sync.NubeException
import com.regtime.data.db.entities.RespuestaRecordatorio
import com.regtime.domain.contexto.TareaUbicacionService
import com.regtime.domain.dia.ReglaException
import com.regtime.domain.focus.FocusVista
import com.regtime.domain.foto.MedicionLuz
import com.regtime.domain.gatekeeper.CategoriaApp
import com.regtime.platform.contexto.ContextoPlataforma
import com.regtime.platform.diagnostics.SpikeStore
import com.regtime.platform.focus.FocusForegroundService
import com.regtime.platform.foto.FotoActivity
import com.regtime.platform.foto.FotoSolicitudes
import com.regtime.platform.permissions.PermissionChecker
import com.regtime.platform.retos.VozIngles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Puente RN → Kotlin. Contrato: src/native/NativeGuardModule.ts.
 * Solo traduce tipos y errores; la lógica vive en los servicios de dominio (DiaService, FocusSessionManager,
 * RecordatorioService, ZonaService, TareaUbicacionService, TareaFotoService, RetoService).
 */
@ReactModule(name = GuardModule.NAME)
class GuardModule(private val reactContext: ReactApplicationContext) :
    NativeGuardModuleSpec(reactContext) {

  companion object {
    const val NAME = "GuardModule"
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
      } catch (e: NubeException) {
        promise.reject("E_SYNC", e.message, e)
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
        Arguments.createMap().apply {
          putBoolean("accessibilityEnabled", PermissionChecker.accesibilidadHabilitada(ctx))
          putBoolean("serviceConnected", SpikeStore.isServiceConnected(ctx))
          putDouble("serviceConnectedAt", SpikeStore.serviceConnectedAt(ctx).toDouble())
          putBoolean("ignoringBatteryOptimizations", PermissionChecker.sinOptimizacionBateria(ctx))
          putBoolean("notificationsEnabled", PermissionChecker.notificacionesPermitidas(ctx))
          putBoolean("ubicacionPrecisa", PermissionChecker.ubicacionPrecisa(ctx))
          putBoolean("ubicacionSegundoPlano", PermissionChecker.ubicacionSegundoPlano(ctx))
          putBoolean("estadisticasUso", PermissionChecker.estadisticasUso(ctx))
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
        val clasificadas = graph.dia.appsClasificadas().associateBy { it.packageName }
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
                putString("categoria", clasificadas[pkg]?.categoria?.name ?: "")
                putBoolean("esRiesgoVisual", clasificadas[pkg]?.esRiesgoVisual == true)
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

  override fun marcarRiesgoVisual(packageName: String, label: String, riesgo: Boolean, promise: Promise) =
      run(promise) { graph.dia.marcarRiesgoVisual(packageName, label, riesgo) }

  // ---------- Protección visual y strikes (CU-09) ----------

  override fun getProteccionVisual(promise: Promise) =
      run(promise) {
        val e = graph.ajustesVisuales.estadisticas()
        val ctx = reactContext.applicationContext
        Arguments.createMap().apply {
          putBoolean("modeloInstalado", graph.clasificadorVisual.disponible)
          putBoolean("capturaDisponible", PermissionChecker.accesibilidadHabilitada(ctx) && SpikeStore.isServiceConnected(ctx))
          putDouble("umbral", graph.ajustesVisuales.umbral.toDouble())
          putInt("appsRiesgo", graph.db.apps().riesgoVisual().size)
          putDouble("capturas", e.capturas.toDouble())
          putDouble("fallidas", e.fallidas.toDouble())
          putDouble("sinCambio", e.sinCambio.toDouble())
          putDouble("inferencias", e.inferencias.toDouble())
          putDouble("msInferenciaPromedio", e.msInferenciaPromedio.toDouble())
          putDouble("enAhorro", e.enAhorro.toDouble())
          putArray("strikesHoy", Arguments.createArray().apply { graph.strikes.delDia().forEach { pushMap(Mappers.strike(it)) } })
        }
      }

  override fun setUmbralVisual(umbral: Double) {
    graph.ajustesVisuales.umbral = umbral.toFloat()
  }

  override fun reportarFalsoPositivo(strikeId: String, promise: Promise) =
      run(promise) { graph.strikes.reportarFalsoPositivo(strikeId) }

  // ---------- Perfiles ----------

  override fun listarPerfiles(promise: Promise) =
      run(promise) { Arguments.createArray().apply { graph.dia.perfiles().forEach { pushMap(Mappers.perfil(it)) } } }

  override fun guardarPerfil(perfil: ReadableMap, promise: Promise) =
      run(promise) { Mappers.perfil(graph.dia.guardarPerfil(Mappers.perfil(perfil) { Uuid7.generate() })) }

  override fun forzarPerfilHoy(perfilId: String, motivo: String, promise: Promise) =
      run(promise) {
        graph.dia.forzarPerfilHoy(perfilId.takeIf { it.isNotEmpty() }, motivo)
        null
      }

  override fun getPerfilForzadoHoy(promise: Promise) = run(promise) { graph.dia.perfilForzadoHoy() ?: "" }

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

  override fun agregarTareaAdHoc(tarea: ReadableMap, promise: Promise) =
      run(promise) { Mappers.tarea(graph.dia.agregarTareaAdHoc(Mappers.tareaNueva(tarea))) }

  override fun posponerTarea(tareaId: String, motivo: String, promise: Promise) =
      run(promise) { graph.dia.posponerTarea(tareaId, motivo).name }

  override fun responderRecordatorio(tareaId: String, respuesta: String, promise: Promise) =
      run(promise) {
        graph.recordatorios.responder(tareaId, Mappers.enumDe<RespuestaRecordatorio>(respuesta, "Respuesta")).name
      }

  override fun completarTareaUbicacion(tareaId: String, alternativaTecnica: String, promise: Promise) =
      run(promise) { graph.tareasUbicacion.completar(tareaId, alternativaTecnica.takeIf { it.isNotEmpty() }).name }

  // ---------- Foto en vivo (RF-07) ----------

  override fun validarPasoConFoto(pasoId: String, promise: Promise) =
      run(promise) { graph.dia.completarPasoConFoto(pasoId, medirLuz()).name }

  override fun completarTareaFoto(tareaId: String, alternativaTecnica: String, promise: Promise) =
      run(promise) {
        if (alternativaTecnica.isNotEmpty()) graph.tareasFoto.alternativa(tareaId, alternativaTecnica).name
        else graph.tareasFoto.completar(tareaId, medirLuz()).name
      }

  /** Abre FotoActivity y espera la medición: la luminancia nunca pasa por JS. */
  private suspend fun medirLuz(): MedicionLuz {
    val (id, espera) = FotoSolicitudes.nueva()
    withContext(Dispatchers.Main) {
      val actividad = reactContext.currentActivity
      val intent = FotoActivity.intent(reactContext, id)
      if (actividad != null) actividad.startActivity(intent)
      else reactContext.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    return when (val r = espera.await()) {
      is FotoSolicitudes.Resultado.Medida -> r.medicion
      FotoSolicitudes.Resultado.Cancelada -> throw ReglaException(ReglaException.CANCELADO, "Foto cancelada")
      FotoSolicitudes.Resultado.SinPermiso -> throw ReglaException(ReglaException.PERMISO, "Permite la cámara para validar con foto")
      is FotoSolicitudes.Resultado.Fallo -> throw ReglaException.regla(r.mensaje)
    }
  }

  // ---------- Métricas y respaldo (CU-10, ADR-004) ----------

  override fun getMetricas(dias: Double, promise: Promise) =
      run(promise) {
        val n = dias.toInt()
        if (n !in 1..366) throw ReglaException.validacion("El rango debe estar entre 1 y 366 días")
        Mappers.metricas(graph.metricas.metricas(n))
      }

  override fun getEstadoSync(promise: Promise) = run(promise) { Mappers.estadoSync(graph.sync.estado()) }

  override fun forzarSync(promise: Promise) =
      run(promise) {
        graph.resumenes.cerrarDiasPendientes()
        graph.sync.sincronizar()
        Mappers.estadoSync(graph.sync.estado())
      }

  override fun iniciarSesionNube(email: String, password: String, promise: Promise) =
      run(promise) { Mappers.estadoSync(graph.sync.iniciarSesion(email, password)) }

  override fun cerrarSesionNube(promise: Promise) = run(promise) { graph.sync.cerrarSesion() }

  override fun openUsageAccessSettings() {
    reactContext.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
  }

  // ---------- Retos de inglés (CU-08) ----------

  override fun solicitarReto(packageName: String, modalidad: String, promise: Promise) =
      run(promise) {
        val m = modalidad.takeIf { it.isNotEmpty() }?.let { Mappers.enumDe<ModalidadReto>(it, "Modalidad") }
        Mappers.reto(graph.retos.solicitar(packageName.takeIf { it.isNotEmpty() }, m))
      }

  override fun responderReto(retoId: String, respuesta: String, modalidad: String, promise: Promise) =
      run(promise) {
        Mappers.resultadoReto(graph.retos.responder(retoId, respuesta, Mappers.enumDe<ModalidadReto>(modalidad, "Modalidad")))
      }

  override fun getProgresoRetos(promise: Promise) = run(promise) { Mappers.progresoRetos(graph.retos.progreso()) }

  override fun getVozDisponible(promise: Promise) = run(promise) { VozIngles.disponible(reactContext.applicationContext) }

  override fun escucharIngles(promise: Promise) =
      run(promise) {
        Arguments.createArray().apply { VozIngles.escuchar(reactContext.applicationContext).forEach(::pushString) }
      }

  override fun abrirApp(packageName: String) {
    reactContext.packageManager.getLaunchIntentForPackage(packageName)?.let {
      reactContext.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
  }

  // ---------- Zonas y contexto ----------

  override fun listarZonas(promise: Promise) =
      run(promise) { Arguments.createArray().apply { graph.zonas.zonas().forEach { pushMap(Mappers.zona(it)) } } }

  override fun guardarZona(zona: ReadableMap, promise: Promise) =
      run(promise) {
        Mappers.zona(graph.zonas.guardar(Mappers.zonaNueva(zona))).also { ContextoPlataforma.reregistrarGeocercas(reactContext) }
      }

  override fun eliminarZona(zonaId: String, promise: Promise) =
      run(promise) {
        graph.zonas.eliminar(zonaId)
        ContextoPlataforma.reregistrarGeocercas(reactContext)
        null
      }

  override fun getContexto(promise: Promise) =
      run(promise) {
        val estado = graph.dia.estadoDia()
        val (fuente, ssid) = graph.contexto.fuente()
        Arguments.createMap().apply {
          putString("contexto", estado.contexto.name)
          putString("fuente", fuente)
          putString("ssid", ssid ?: "")
        }
      }

  override fun getLecturaActual(promise: Promise) =
      run(promise) {
        Mappers.lectura(graph.sensorUbicacion.ssid(), graph.sensorUbicacion.lectura(TareaUbicacionService.TIMEOUT_MS))
      }

  // ---------- Focus Timer ----------

  override fun getFocus(promise: Promise) = run(promise) { Mappers.focus(graph.focus.vista()) }

  override fun iniciarFocus(tareaId: String, promise: Promise) = focus(promise) { graph.focus.iniciar(tareaId) }

  override fun pausarFocus(promise: Promise) = focus(promise) { graph.focus.pausar() }

  override fun reanudarFocus(promise: Promise) = focus(promise) { graph.focus.reanudar() }

  override fun cancelarFocus(promise: Promise) =
      focus(promise) {
        graph.focus.cancelar()
        null
      }

  override fun cerrarFocus(nota: String, promise: Promise) =
      run(promise) {
        graph.focus.cerrar(nota).name.also { FocusForegroundService.sincronizar(reactContext) }
      }

  /** Comando de foco + refresco de la notificación (la app está en primer plano: puede iniciarla). */
  private fun focus(promise: Promise, block: suspend () -> FocusVista?) =
      run(promise) {
        val vista = block()
        FocusForegroundService.sincronizar(reactContext)
        vista?.let(Mappers::focus)
      }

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

}
