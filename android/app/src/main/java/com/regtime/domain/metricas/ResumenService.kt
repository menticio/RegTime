package com.regtime.domain.metricas

import com.regtime.data.db.AppDatabase
import com.regtime.data.db.entities.ResumenJornadaEntity
import com.regtime.data.db.entities.SyncMeta
import com.regtime.data.db.entities.TipoEvento
import com.regtime.data.repo.DaySnapshotRepository
import com.regtime.domain.gatekeeper.CategoriaApp
import com.regtime.domain.gatekeeper.EstadoPaso
import com.regtime.domain.gatekeeper.EstadoTarea
import java.time.LocalDate

/**
 * Cierra los días lógicos ya terminados en `resumen_jornada` (Documentation/07 §4, Fase 5). El
 * resumen es un snapshot: una vez cerrado no se recalcula. Solo se cierran días con actividad.
 */
class ResumenService(
    private val db: AppDatabase,
    private val repo: DaySnapshotRepository,
    private val uso: UsoApps? = null,
) {

  /** Devuelve cuántos días se cerraron. Idempotente. */
  suspend fun cerrarDiasPendientes(): Int {
    val hoy = repo.resolverDia()
    val cerradas = db.resumenes().fechasCerradas().toSet()
    val pendientes = db.resumenes().diasConActividadAntesDe(hoy.fecha).filter { it !in cerradas }
    pendientes.forEach { db.resumenes().insertar(calcular(it, hoy.ahora.wallMs)) }
    return pendientes.size
  }

  suspend fun calcular(fecha: LocalDate, ahoraMs: Long): ResumenJornadaEntity {
    val perfil = repo.perfilDe(fecha)
    val desde = repo.inicioDia(fecha)
    val hasta = repo.inicioDia(fecha.plusDays(1))

    val registros = db.rutina().registros(fecha).associateBy { it.pasoId }
    // Rutina cumplida: todos los pasos completados o en validación técnica (RN-09).
    val rutinaOk =
        db.rutina().pasosActivos(perfil.id).all {
          registros[it.id]?.estado.let { e -> e == EstadoPaso.COMPLETADO || e == EstadoPaso.PENDIENTE_VALIDACION_TECNICA }
        }
    val tareas = db.tareas().delDia(fecha)
    val ocio = db.apps().todas().filter { it.categoria == CategoriaApp.ENTRETENIMIENTO }.map { it.packageName }.toSet()

    return ResumenJornadaEntity(
        fechaLogica = fecha,
        perfilId = perfil.id,
        checkinATiempo = db.checkins().para(fecha)?.aTiempo == true,
        modoEstricto = repo.modoEstricto(fecha),
        rutinaOk = rutinaOk,
        tareasVerificadas = tareas.count { it.estado == EstadoTarea.VERIFICADA },
        tareasTotales = tareas.size,
        minutosFoco = (db.resumenes().segundosFocoCompletados(fecha) / 60).toInt(),
        retosAprobados = db.resumenes().retosAprobados(desde, hasta),
        strikes = db.resumenes().strikes(fecha),
        manipulaciones = db.resumenes().eventos(fecha, TipoEvento.MANIPULACION),
        minutosEntretenimiento = if (ocio.isEmpty()) 0 else uso?.minutosEnPrimerPlano(ocio, desde, hasta),
        cerradoEn = ahoraMs,
        sync = SyncMeta.new(ahoraMs),
    )
  }
}
