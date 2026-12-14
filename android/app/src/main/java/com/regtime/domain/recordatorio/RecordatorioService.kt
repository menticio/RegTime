package com.regtime.domain.recordatorio

import androidx.room.withTransaction
import com.regtime.core.id.Uuid7
import com.regtime.data.db.AppDatabase
import com.regtime.data.db.entities.RecordatorioEntity
import com.regtime.data.db.entities.RespuestaRecordatorio
import com.regtime.data.db.entities.SyncMeta
import com.regtime.data.db.entities.TareaEntity
import com.regtime.data.db.entities.TipoValidacion
import com.regtime.data.repo.DaySnapshotRepository
import com.regtime.domain.dia.DiaService
import com.regtime.domain.dia.ReglaException
import com.regtime.domain.gatekeeper.DaySnapshot
import com.regtime.domain.gatekeeper.EstadoTarea

/** Puerto de plataforma: mostrar el aviso (notificación). */
fun interface AvisoObligacion {
  fun mostrar(tarea: TareaEntity)
}

/** CU-06: avisos de obligaciones de empresa durante el uso neutro, con historial y respuestas. */
class RecordatorioService(
    private val db: AppDatabase,
    private val repo: DaySnapshotRepository,
    private val dia: DiaService,
) {

  /** Si toca, registra un aviso y devuelve la tarea a recordar. */
  suspend fun quizasRecordar(s: DaySnapshot): TareaEntity? {
    val perfil = repo.resolverDia(s.ahora).perfil
    return db.withTransaction {
      val tareas = db.tareas().delDia(s.fechaLogica)
      val historial = db.recordatorios().delDia(s.fechaLogica)
      val ultimos = historial.groupBy { it.tareaId }.mapValues { (_, r) -> r.maxOf { it.mostradoEn } }
      val tarea =
          SelectorRecordatorio.elegir(
              tareas, ultimos, s.ahora.wallMs, s.franja, perfil.intervaloRecordatorioMin, s.focus != null)
              ?: return@withTransaction null
      // El aviso anterior de la misma tarea que nadie respondió queda como ignorado.
      historial
          .filter { it.tareaId == tarea.id && it.respuesta == null }
          .forEach { db.recordatorios().upsert(it.copy(respuesta = RespuestaRecordatorio.IGNORADO, sync = it.sync.touch(s.ahora.wallMs))) }
      db.recordatorios()
          .insertar(
              RecordatorioEntity(
                  id = Uuid7.generate(s.ahora.wallMs),
                  tareaId = tarea.id,
                  mostradoEn = s.ahora.wallMs,
                  sync = SyncMeta.new(s.ahora.wallMs)))
      tarea
    }
  }

  /**
   * Respuesta del usuario. SI completa la validación solo si es CONFIRMACION; otros métodos
   * necesitan su propio flujo y lanzan E_REGLA para que la UI lo abra.
   */
  suspend fun responder(tareaId: String, respuesta: RespuestaRecordatorio): EstadoTarea {
    val ahora = repo.resolverDia().ahora.wallMs
    val resultado =
        when (respuesta) {
          RespuestaRecordatorio.SI -> {
            val tarea = db.tareas().porId(tareaId) ?: throw ReglaException(ReglaException.NO_ENCONTRADO, "Tarea no encontrada")
            if (tarea.tipoValidacion != TipoValidacion.CONFIRMACION) {
              throw ReglaException.regla("Esta tarea se valida con ${tarea.tipoValidacion}: ábrela en RegTime")
            }
            dia.confirmarTarea(tareaId, "Confirmada desde recordatorio")
          }
          RespuestaRecordatorio.POSPONER -> dia.posponerTarea(tareaId, "Pospuesta desde recordatorio")
          RespuestaRecordatorio.AUN_NO, RespuestaRecordatorio.IGNORADO ->
              db.tareas().porId(tareaId)?.estado ?: throw ReglaException(ReglaException.NO_ENCONTRADO, "Tarea no encontrada")
        }
    db.recordatorios().ultimo(tareaId)?.takeIf { it.respuesta == null }?.let {
      db.recordatorios().upsert(it.copy(respuesta = respuesta, sync = it.sync.touch(ahora)))
    }
    return resultado
  }
}
