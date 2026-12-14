package com.regtime.bridge

import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.ReadableMap
import com.facebook.react.bridge.WritableMap
import com.regtime.data.db.entities.CategoriaTarea
import com.regtime.data.db.entities.PerfilEntity
import com.regtime.data.db.entities.RigorFocus
import com.regtime.data.db.entities.SyncMeta
import com.regtime.data.db.entities.TareaEntity
import com.regtime.data.db.entities.TipoValidacion
import com.regtime.data.db.entities.TipoValidacionPaso
import com.regtime.data.repo.DaySnapshotRepository
import com.regtime.domain.dia.DiaService
import com.regtime.domain.dia.EstadoDia
import com.regtime.domain.dia.PasoNuevo
import com.regtime.domain.dia.ReglaException
import com.regtime.domain.dia.TareaNueva
import com.regtime.domain.focus.FocusVista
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
      )
}
