package com.regtime.data.repo

import com.regtime.core.id.Uuid7
import com.regtime.core.time.Clock
import com.regtime.core.time.DayClock
import com.regtime.core.time.Deadline
import com.regtime.core.time.DiasSemana
import com.regtime.core.time.Franja
import com.regtime.core.time.TimePoint
import com.regtime.data.db.AppDatabase
import com.regtime.data.db.entities.EstadoSesion
import com.regtime.data.db.entities.EventoAuditoriaEntity
import com.regtime.data.db.entities.PerfilEntity
import com.regtime.data.db.entities.SyncMeta
import com.regtime.data.db.entities.TipoEvento
import com.regtime.domain.contexto.ContextTracker
import com.regtime.domain.gatekeeper.Concesion
import com.regtime.domain.gatekeeper.Contexto
import com.regtime.domain.gatekeeper.DaySnapshot
import com.regtime.domain.gatekeeper.Enfriamiento
import com.regtime.domain.gatekeeper.EstadoPaso
import com.regtime.domain.gatekeeper.FocusActivo
import com.regtime.domain.gatekeeper.PasoRutinaHecho
import com.regtime.domain.gatekeeper.TareaHecho
import com.regtime.domain.strikes.ReglasStrike
import java.time.LocalDate
import java.time.LocalTime
import org.json.JSONArray

/** Día lógico resuelto en un instante: fecha, perfil efectivo y el instante mismo. */
data class DiaResuelto(val ahora: TimePoint, val fecha: LocalDate, val perfil: PerfilEntity)

/**
 * Construye el [DaySnapshot] inmutable a partir de los hechos guardados en Room (ADR-007).
 * No decide nada: el Gatekeeper es quien evalúa.
 */
class DaySnapshotRepository(
    private val db: AppDatabase,
    private val clock: Clock,
    /** Fase 3. Sin tracker el contexto es DESCONOCIDO (nunca se asume una zona, RN-03). */
    private val contextTracker: ContextTracker? = null,
    private val listaDura: () -> Set<String>,
) {

  /** Garantiza que siempre haya un perfil efectivo (primera ejecución). */
  suspend fun asegurarPerfilPorDefecto(): PerfilEntity {
    db.perfiles().activos().firstOrNull()?.let { return it }
    val ahora = clock.nowWallMs()
    val perfil =
        PerfilEntity(
            id = Uuid7.generate(ahora),
            nombre = "General",
            diasSemana = DiasSemana.TODOS,
            esPredeterminado = true,
            horaDespertar = LocalTime.of(4, 0),
            horaLimiteNoche = LocalTime.of(23, 0),
            sync = SyncMeta.new(ahora),
        )
    db.perfiles().upsert(perfil)
    return perfil
  }

  /** RF-05 (check-in tardío o ausente; nunca el primer día) o RN-11 (manipulación el día anterior). */
  suspend fun modoEstricto(fecha: LocalDate): Boolean =
      (db.checkins().para(fecha)?.aTiempo != true && db.checkins().hayAnteriorA(fecha)) ||
          db.auditoria().hayEvento(fecha.minusDays(1), TipoEvento.MANIPULACION)

  /** Perfil efectivo de cualquier día lógico (override del día o perfil por días de la semana). */
  suspend fun perfilDe(fecha: LocalDate): PerfilEntity {
    val perfiles = db.perfiles().activos().ifEmpty { listOf(asegurarPerfilPorDefecto()) }
    return PerfilResolver.efectivo(perfiles, fecha, db.perfiles().override(fecha)?.perfilId) ?: perfiles.first()
  }

  /** Instante (epoch ms) en que empieza el día lógico [fecha]: la hora de despertar de su perfil (RN-07). */
  suspend fun inicioDia(fecha: LocalDate): Long =
      fecha.atTime(perfilDe(fecha).horaDespertar).atZone(clock.zone()).toInstant().toEpochMilli()

  suspend fun resolverDia(ahora: TimePoint = TimePoint.from(clock)): DiaResuelto {
    val perfiles = db.perfiles().activos().ifEmpty { listOf(asegurarPerfilPorDefecto()) }
    val local = DayClock.localDateTime(ahora.wallMs, ahora.zone).toLocalDate()
    // Solo dos fechas candidatas pueden ser el día lógico: hoy y ayer (calendario).
    val overrides = listOf(local, local.minusDays(1)).associateWith { db.perfiles().override(it)?.perfilId }
    val perfilDe = { d: LocalDate ->
      checkNotNull(PerfilResolver.efectivo(perfiles, d, overrides[d]))
    }
    val fecha = DayClock.fechaLogica(ahora.wallMs, ahora.zone) { PerfilResolver.horario(perfilDe(it)) }
    return DiaResuelto(ahora, fecha, perfilDe(fecha))
  }

  suspend fun snapshot(ahora: TimePoint = TimePoint.from(clock)): DaySnapshot {
    val dia = resolverDia(ahora)
    val horario = PerfilResolver.horario(dia.perfil)
    val hora: LocalTime = DayClock.localDateTime(ahora.wallMs, ahora.zone).toLocalTime()

    val checkinHoy = db.checkins().para(dia.fecha)
    val modoEstricto = modoEstricto(dia.fecha)

    val registros = db.rutina().registros(dia.fecha).associateBy { it.pasoId }
    val pasos =
        db.rutina().pasosActivos(dia.perfil.id).map {
          PasoRutinaHecho(it.id, registros[it.id]?.estado ?: EstadoPaso.PENDIENTE)
        }
    val tareas =
        db.tareas().delDia(dia.fecha).map {
          TareaHecho(it.id, it.estado, it.requeridaParaOcio, it.esCritica, it.horaLimite)
        }
    val concesiones =
        db.concesiones().vigentesDelDia(dia.fecha).map {
          Concesion(it.id, it.packageName, Deadline(it.hasta, it.hastaElapsed, it.bootCount), it.revocadaEn != null)
        }

    val focus =
        db.focus().vivas().firstOrNull()?.let { sesion ->
          FocusActivo(
              sesion.id,
              appsPermitidas(db.tareas().porId(sesion.tareaId)?.appsPermitidasJson),
              listaParaCierre = sesion.estado == EstadoSesion.LISTA_PARA_CIERRE,
          )
        }

    // Fila 1 (RN-04): enfriamiento o bloqueo del día por strikes, vigente en pared o monotónico.
    val enfriamiento =
        ReglasStrike.bloqueoVigente(db.strikes().delDia(dia.fecha), ahora)?.let {
          Enfriamiento(checkNotNull(ReglasStrike.bloqueo(it)), it.packageName)
        }

    val contexto =
        contextTracker?.contexto(ahora, dia.fecha, horario.jornadaInicio != null) { ms -> franjaEn(ahora, ms) }
            ?: Contexto.DESCONOCIDO

    return DaySnapshot(
        ahora = ahora,
        fechaLogica = dia.fecha,
        franja = DayClock.franja(hora, horario),
        dentroVentanaOcio = DayClock.dentroVentanaOcio(hora, horario),
        minutosHastaLimiteNoche = DayClock.minutosHastaLimiteNoche(hora, horario),
        modoEstricto = modoEstricto,
        listaHoyRegistrada = checkinHoy != null,
        checkinEstaNocheHecho = db.checkins().para(dia.fecha.plusDays(1)) != null,
        retosHabilitados = dia.perfil.retosInglesHabilitados,
        contexto = contexto,
        pasosRutina = pasos,
        tareas = tareas,
        concesiones = concesiones,
        enfriamiento = enfriamiento,
        focus = focus,
        listaDura = listaDura(),
        categorias = db.apps().todas().associate { it.packageName to it.categoria },
    )
  }

  /** Franja horaria de otro instante, con el perfil efectivo de ese día lógico. */
  private suspend fun franjaEn(ahora: TimePoint, wallMs: Long): Franja {
    val dia = resolverDia(ahora.copy(wallMs = wallMs))
    return DayClock.franja(DayClock.localDateTime(wallMs, ahora.zone).toLocalTime(), PerfilResolver.horario(dia.perfil))
  }

  suspend fun auditar(
      ahora: TimePoint,
      fecha: LocalDate,
      tipo: TipoEvento,
      entidad: String? = null,
      entidadId: String? = null,
      deEstado: String? = null,
      aEstado: String? = null,
      motivo: String? = null,
  ) {
    db.auditoria()
        .insertar(
            EventoAuditoriaEntity(
                id = Uuid7.generate(ahora.wallMs),
                ocurridoEn = ahora.wallMs,
                fechaLogica = fecha,
                tipo = tipo,
                entidad = entidad,
                entidadId = entidadId,
                deEstado = deEstado,
                aEstado = aEstado,
                motivo = motivo,
                sync = SyncMeta.new(ahora.wallMs),
            ))
  }

  companion object {
    /** apps_permitidas_json: arreglo JSON de package names (lista blanca de la tarea). */
    fun appsPermitidas(json: String?): Set<String> {
      if (json.isNullOrBlank()) return emptySet()
      val arreglo = JSONArray(json)
      return (0 until arreglo.length()).map { arreglo.getString(it) }.toSet()
    }
  }
}
