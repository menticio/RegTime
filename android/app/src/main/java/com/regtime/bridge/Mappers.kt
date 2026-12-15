package com.regtime.bridge

import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.ReadableMap
import com.facebook.react.bridge.WritableMap
import com.regtime.data.db.entities.CategoriaTarea
import com.regtime.data.db.entities.PerfilEntity
import com.regtime.data.db.entities.ResumenJornadaEntity
import com.regtime.data.db.entities.RigorFocus
import com.regtime.data.db.entities.StrikeEntity
import com.regtime.data.db.entities.SyncMeta
import com.regtime.data.db.entities.TareaEntity
import com.regtime.data.db.entities.TipoValidacion
import com.regtime.data.db.entities.TipoContextoZona
import com.regtime.data.db.entities.TipoValidacionPaso
import com.regtime.data.repo.DaySnapshotRepository
import com.regtime.data.sync.EstadoSync
import com.regtime.domain.contexto.Lectura
import com.regtime.domain.contexto.ZonaConRedes
import com.regtime.domain.contexto.ZonaNueva
import com.regtime.domain.dia.DiaService
import com.regtime.domain.dia.EstadoDia
import com.regtime.domain.dia.PasoNuevo
import com.regtime.domain.dia.ReglaException
import com.regtime.domain.dia.TareaNueva
import com.regtime.domain.focus.FocusVista
import com.regtime.domain.metricas.Metricas
import com.regtime.domain.retos.ProgresoRetos
import com.regtime.domain.retos.ResultadoReto
import com.regtime.domain.retos.RetoVista
import java.time.LocalTime
import java.time.format.DateTimeParseException

/** Traducción entre los tipos del contrato (src/native/NativeGuardModule.ts) y el dominio. */
internal object Mappers {

  fun hora(texto: String?): LocalTime? =
      texto?.trim()?.takeIf { it.isNotEmpty() }?.let {
        try {
          LocalTime.parse(if (it.length == 4) "0$it" else it)
        } catch (e: DateTimeParseException) {
          throw ReglaException.validacion("Hora inválida: «$it» (usa HH:MM)")
        }
      }

  private fun texto(h: LocalTime?): String = h?.let { "%02d:%02d".format(it.hour, it.minute) } ?: ""

  inline fun <reified E : Enum<E>> enumDe(valor: String?, campo: String): E =
      enumValues<E>().firstOrNull { it.name == valor } ?: throw ReglaException.validacion("$campo inválido: «$valor»")

  fun estadoDia(e: EstadoDia): WritableMap =
      Arguments.createMap().apply {
        putString("fechaLogica", e.fechaLogica.toString())
        putString("fase", e.fase.name)
        putString("franja", e.franja.name)
        putArray("motivosSinOcio", Arguments.fromList(e.motivosSinOcio.map { it.name }))
        putBoolean("modoEstricto", e.modoEstricto)
        putString("perfilId", e.perfilId)
        putString("perfilNombre", e.perfilNombre)
        putInt("pasosCompletados", e.pasosCompletados)
        putInt("pasosTotales", e.pasosTotales)
        putInt("tareasVerificadas", e.tareasVerificadas)
        putInt("tareasTotales", e.tareasTotales)
        putBoolean("checkinEstaNocheHecho", e.checkinEstaNocheHecho)
        putString("fechaCheckinObjetivo", e.fechaCheckinObjetivo.toString())
        putDouble("concesionHastaMs", (e.concesionHastaMs ?: -1L).toDouble())
        putString("contexto", e.contexto.name)
        putDouble("enfriamientoHastaMs", (e.enfriamientoHastaMs ?: -1L).toDouble())
      }

  fun perfil(p: PerfilEntity): WritableMap =
      Arguments.createMap().apply {
        putString("id", p.id)
        putString("nombre", p.nombre)
        putInt("diasSemana", p.diasSemana)
        putBoolean("esPredeterminado", p.esPredeterminado)
        putString("horaDespertar", texto(p.horaDespertar))
        putString("horaLimiteNoche", texto(p.horaLimiteNoche))
        putString("jornadaInicio", texto(p.jornadaInicio))
        putString("jornadaFin", texto(p.jornadaFin))
        putString("ventanaOcioInicio", texto(p.ventanaOcioInicio))
        putString("ventanaOcioFin", texto(p.ventanaOcioFin))
        putInt("minTareas", p.minTareas)
        putInt("maxTareas", p.maxTareas)
        putString("rigorFocus", p.rigorFocus.name)
        putInt("intervaloRecordatorioMin", p.intervaloRecordatorioMin)
        putInt("duracionConcesionMin", p.duracionConcesionMin)
        putInt("enfriamientoMinStrike3", p.enfriamientoMinStrike3)
        putBoolean("retosInglesHabilitados", p.retosInglesHabilitados)
      }

  /** El SyncMeta lo fija DiaService al guardar; aquí va uno provisional. */
  fun perfil(m: ReadableMap, nuevoId: () -> String): PerfilEntity =
      PerfilEntity(
          id = m.getString("id")?.takeIf { it.isNotBlank() } ?: nuevoId(),
          nombre = m.getString("nombre").orEmpty().trim(),
          diasSemana = m.getInt("diasSemana"),
          esPredeterminado = m.getBoolean("esPredeterminado"),
          horaDespertar = hora(m.getString("horaDespertar")) ?: throw ReglaException.validacion("Falta la hora de despertar"),
          horaLimiteNoche = hora(m.getString("horaLimiteNoche")) ?: throw ReglaException.validacion("Falta la hora límite nocturna"),
          jornadaInicio = hora(m.getString("jornadaInicio")),
          jornadaFin = hora(m.getString("jornadaFin")),
          ventanaOcioInicio = hora(m.getString("ventanaOcioInicio")),
          ventanaOcioFin = hora(m.getString("ventanaOcioFin")),
          minTareas = m.getInt("minTareas"),
          maxTareas = m.getInt("maxTareas"),
          rigorFocus = enumDe<RigorFocus>(m.getString("rigorFocus"), "Rigor"),
          intervaloRecordatorioMin = m.getInt("intervaloRecordatorioMin"),
          duracionConcesionMin = m.getInt("duracionConcesionMin"),
          enfriamientoMinStrike3 = m.getInt("enfriamientoMinStrike3"),
          retosInglesHabilitados = m.getBoolean("retosInglesHabilitados"),
          sync = SyncMeta.new(0),
      )

  fun paso(d: DiaService.PasoDelDia): WritableMap =
      Arguments.createMap().apply {
        putString("id", d.paso.id)
        putString("nombre", d.paso.nombre)
        putString("tipoValidacion", d.paso.tipoValidacion.name)
        putInt("segundosMinimos", d.paso.segundosMinimos ?: 0)
        putString("estado", d.registro?.estado?.name ?: "PENDIENTE")
        val iniciado =
            d.registro?.takeIf { it.metodoUsado == "TEMPORIZADOR_INICIADO" }?.evidenciaJson?.let {
              org.json.JSONObject(it).optLong("inicio", -1)
            } ?: -1L
        putDouble("iniciadoEn", iniciado.toDouble())
      }

  fun pasoNuevo(m: ReadableMap): PasoNuevo =
      PasoNuevo(
          id = m.getString("id")?.takeIf { it.isNotBlank() },
          nombre = m.getString("nombre").orEmpty(),
          tipoValidacion = enumDe<TipoValidacionPaso>(m.getString("tipoValidacion"), "Tipo de paso"),
          segundosMinimos = m.getInt("segundosMinimos").takeIf { it > 0 },
      )

  fun tarea(t: TareaEntity): WritableMap =
      Arguments.createMap().apply {
        putString("id", t.id)
        putString("titulo", t.titulo)
        putString("categoria", t.categoria.name)
        putString("tipoValidacion", t.tipoValidacion.name)
        putBoolean("requeridaParaOcio", t.requeridaParaOcio)
        putBoolean("esCritica", t.esCritica)
        putString("horaLimite", t.horaLimite?.toString() ?: "")
        putString("estado", t.estado.name)
        putInt("minutosRequeridos", t.minutosRequeridos ?: 0)
        putArray("appsPermitidas", Arguments.fromList(DaySnapshotRepository.appsPermitidas(t.appsPermitidasJson).toList()))
        putString("origen", t.origen.name)
        putBoolean("esTardia", t.esTardia)
        putString("motivoPosposicion", t.motivoPosposicion ?: "")
        putString("zonaRequeridaId", t.zonaRequeridaId ?: "")
      }

  fun zona(z: ZonaConRedes): WritableMap =
      Arguments.createMap().apply {
        putString("id", z.zona.id)
        putString("nombre", z.zona.nombre)
        putString("tipo", z.zona.tipoContexto.name)
        putBoolean("tieneCoordenadas", z.zona.latitud != null)
        putDouble("latitud", z.zona.latitud ?: 0.0)
        putDouble("longitud", z.zona.longitud ?: 0.0)
        putInt("radioMetros", z.zona.radioMetros)
        putArray("ssids", Arguments.fromList(z.ssids))
      }

  fun zonaNueva(m: ReadableMap): ZonaNueva {
    val coords = m.getBoolean("tieneCoordenadas")
    return ZonaNueva(
        id = m.getString("id")?.takeIf { it.isNotBlank() },
        nombre = m.getString("nombre").orEmpty(),
        tipo = enumDe<TipoContextoZona>(m.getString("tipo"), "Tipo de zona"),
        latitud = if (coords) m.getDouble("latitud") else null,
        longitud = if (coords) m.getDouble("longitud") else null,
        radioMetros = m.getInt("radioMetros"),
        ssids = m.getArray("ssids")?.let { a -> (0 until a.size()).mapNotNull { a.getString(it) } } ?: emptyList(),
    )
  }

  fun lectura(ssid: String?, l: Lectura?): WritableMap =
      Arguments.createMap().apply {
        putString("ssid", ssid ?: "")
        putBoolean("tieneUbicacion", l != null)
        putDouble("latitud", l?.latitud ?: 0.0)
        putDouble("longitud", l?.longitud ?: 0.0)
        putDouble("precisionM", (l?.precisionM ?: 0f).toDouble())
        putBoolean("simulada", l?.simulada ?: false)
      }

  fun focus(v: FocusVista?): WritableMap =
      Arguments.createMap().apply {
        putString("sesionId", v?.sesion?.id ?: "")
        putString("tareaId", v?.tarea?.id ?: "")
        putString("tareaTitulo", v?.tarea?.titulo ?: "")
        putString("estado", v?.sesion?.estado?.name ?: "")
        putString("rigor", v?.sesion?.rigorAplicado?.name ?: "")
        putDouble("segundosValidos", (v?.segundosValidos ?: 0L).toDouble())
        putDouble("segundosRequeridos", (v?.segundosRequeridos ?: 0L).toDouble())
        putBoolean("enPausa", v?.enPausa ?: false)
        putInt("interrupciones", v?.sesion?.interrupcionesApp ?: 0)
      }

  fun tareaNueva(m: ReadableMap): TareaNueva =
      TareaNueva(
          titulo = m.getString("titulo").orEmpty(),
          categoria = enumDe<CategoriaTarea>(m.getString("categoria"), "Categoría"),
          tipoValidacion = enumDe<TipoValidacion>(m.getString("tipoValidacion"), "Validación"),
          requeridaParaOcio = m.getBoolean("requeridaParaOcio"),
          esCritica = m.getBoolean("esCritica"),
          horaLimite = hora(m.getString("horaLimite")),
          minutosRequeridos = if (m.hasKey("minutosRequeridos")) m.getInt("minutosRequeridos").takeIf { it > 0 } else null,
          appsPermitidas =
              m.getArray("appsPermitidas")?.let { a -> (0 until a.size()).mapNotNull { a.getString(it) } } ?: emptyList(),
          zonaRequeridaId = if (m.hasKey("zonaRequeridaId")) m.getString("zonaRequeridaId")?.takeIf { it.isNotBlank() } else null,
      )

  fun reto(v: RetoVista): WritableMap =
      Arguments.createMap().apply {
        putString("retoId", v.retoId)
        putString("modalidad", v.modalidad.name)
        putString("significado", v.significado)
        putString("ejemplo", v.ejemplo.orEmpty())
        putArray("opciones", Arguments.createArray().apply { v.opciones.forEach(::pushString) })
        putString("paquete", v.paquete.orEmpty())
        putInt("intento", v.intento)
        putString("pista", v.pista.orEmpty())
      }

  fun resultadoReto(r: ResultadoReto): WritableMap =
      Arguments.createMap().apply {
        putBoolean("aprobado", r.aprobado)
        putString("correcta", r.correcta.orEmpty())
        putString("pista", r.pista.orEmpty())
        if (r.siguiente != null) putMap("siguiente", reto(r.siguiente)) else putNull("siguiente")
        putDouble("concesionHastaMs", (r.concesionHastaMs ?: -1L).toDouble())
        putString("sinConcesion", r.sinConcesion.orEmpty())
      }

  fun progresoRetos(p: ProgresoRetos): WritableMap =
      Arguments.createMap().apply {
        putArray("porCaja", Arguments.createArray().apply { p.porCaja.forEach(::pushInt) })
        putInt("total", p.total)
        putInt("aciertosHoy", p.aciertosHoy)
      }

  fun metricas(m: Metricas): WritableMap =
      Arguments.createMap().apply {
        putInt("dias", m.dias)
        putInt("diasCerrados", m.diasCerrados)
        putInt("rutinasCumplidas", m.rutinasCumplidas)
        putInt("checkinsATiempo", m.checkinsATiempo)
        putInt("diasModoEstricto", m.diasModoEstricto)
        putInt("tareasVerificadas", m.tareasVerificadas)
        putInt("tareasTotales", m.tareasTotales)
        putInt("minutosFoco", m.minutosFoco)
        putInt("retosAprobados", m.retosAprobados)
        putInt("strikes", m.strikes)
        putInt("manipulaciones", m.manipulaciones)
        putInt("diasLimpios", m.diasLimpios)
        putInt("minutosEntretenimiento", m.minutosEntretenimiento ?: -1)
        putArray("resumenes", Arguments.createArray().apply { m.resumenes.forEach { pushMap(resumen(it)) } })
      }

  private fun resumen(r: ResumenJornadaEntity): WritableMap =
      Arguments.createMap().apply {
        putString("fechaLogica", r.fechaLogica.toString())
        putBoolean("checkinATiempo", r.checkinATiempo)
        putBoolean("modoEstricto", r.modoEstricto)
        putBoolean("rutinaOk", r.rutinaOk)
        putInt("tareasVerificadas", r.tareasVerificadas)
        putInt("tareasTotales", r.tareasTotales)
        putInt("minutosFoco", r.minutosFoco)
        putInt("retosAprobados", r.retosAprobados)
        putInt("strikes", r.strikes)
        putInt("manipulaciones", r.manipulaciones)
        putInt("minutosEntretenimiento", r.minutosEntretenimiento ?: -1)
      }

  fun estadoSync(e: EstadoSync): WritableMap =
      Arguments.createMap().apply {
        putBoolean("configurado", e.configurado)
        putString("email", e.email.orEmpty())
        putInt("pendientes", e.pendientes)
        putDouble("ultimoExitoMs", (e.ultimoExitoMs ?: -1L).toDouble())
        putString("ultimoError", e.ultimoError.orEmpty())
      }

  fun strike(s: StrikeEntity): WritableMap =
      Arguments.createMap().apply {
        putString("id", s.id)
        putInt("ciclo", s.ciclo)
        putInt("numero", s.numero)
        putString("packageName", s.packageName)
        putDouble("puntuacion", s.puntuacion)
        putDouble("ocurridoEn", s.ocurridoEn.toDouble())
        putString("alcance", s.alcance?.name.orEmpty())
        putDouble("bloqueadoHasta", (s.bloqueadoHasta ?: -1L).toDouble())
        putBoolean("falsoPositivo", s.falsoPositivo)
      }
}
