package com.regtime.domain.dia

import androidx.room.withTransaction
import com.regtime.data.db.AppDatabase
import com.regtime.data.db.entities.TareaEntity
import com.regtime.data.db.entities.TipoEvento
import com.regtime.data.repo.DaySnapshotRepository
import com.regtime.domain.gatekeeper.EstadoTarea
import org.json.JSONObject

/** Persistencia común de las tareas que se validan con evidencia (UBICACION, FOTO). */
object TareaEvidencia {
  /** Marca de RN-06: hubo un fallo técnico hoy y la alternativa queda habilitada. */
  const val CLAVE_FALLO = "falloTecnicoEn"

  suspend fun deHoy(db: AppDatabase, tareaId: String, fecha: String): TareaEntity {
    val tarea = db.tareas().porId(tareaId)?.takeIf { it.sync.deletedAt == null }
        ?: throw ReglaException(ReglaException.NO_ENCONTRADO, "Tarea no encontrada")
    if (tarea.fechaLogica.toString() != fecha) throw ReglaException.regla("Solo se pueden completar tareas de hoy")
    return tarea
  }

  /** RN-06: la alternativa solo se acepta si antes quedó registrado un fallo técnico. */
  suspend fun alternativa(
      db: AppDatabase,
      repo: DaySnapshotRepository,
      tarea: TareaEntity,
      texto: String,
      ahoraMs: Long,
      falloRequerido: String,
  ) {
    if (texto.isBlank()) throw ReglaException.validacion("Indica qué alternativa completaste")
    val evidencia = evidencia(tarea)
    if (!evidencia.has(CLAVE_FALLO)) throw ReglaException.regla("La alternativa solo está disponible tras $falloRequerido")
    guardar(db, repo, tarea, EstadoTarea.PENDIENTE_VALIDACION_TECNICA, evidencia.put("alternativa", texto.trim()), ahoraMs, texto.trim())
  }

  fun evidencia(tarea: TareaEntity): JSONObject = tarea.evidenciaJson?.let(::JSONObject) ?: JSONObject()

  suspend fun guardar(
      db: AppDatabase,
      repo: DaySnapshotRepository,
      t: TareaEntity,
      estado: EstadoTarea,
      evidencia: JSONObject,
      ahoraMs: Long,
      motivo: String? = null,
  ) {
    val verificada = estado == EstadoTarea.VERIFICADA
    val nueva =
        t.copy(
            estado = estado,
            evidenciaJson = evidencia.toString(),
            completadaEn = if (verificada || estado == EstadoTarea.PENDIENTE_VALIDACION_TECNICA) ahoraMs else t.completadaEn,
            esTardia = t.esTardia || (verificada && t.horaLimite != null && ahoraMs > t.horaLimite),
            sync = t.sync.touch(ahoraMs))
    db.withTransaction {
      db.tareas().upsert(nueva)
      if (t.estado != estado) {
        val dia = repo.resolverDia()
        repo.auditar(dia.ahora, t.fechaLogica, TipoEvento.TAREA, "tareas_diarias", t.id, t.estado.name, estado.name, motivo)
      }
    }
  }
}
