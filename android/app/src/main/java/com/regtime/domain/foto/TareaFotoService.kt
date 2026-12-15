package com.regtime.domain.foto

import com.regtime.data.db.AppDatabase
import com.regtime.data.db.entities.TipoValidacion
import com.regtime.data.repo.DaySnapshotRepository
import com.regtime.domain.dia.ReglaException
import com.regtime.domain.dia.TareaEvidencia
import com.regtime.domain.gatekeeper.EstadoTarea

/** Resultado visible para la UI. BAJA_LUZ habilita la alternativa técnica (RN-06). */
enum class ResultadoFoto { VERIFICADA, COMPLETADO, PENDIENTE_VALIDACION_TECNICA, BAJA_LUZ }

/** RF-07: tareas FOTO. La medición la toma la cámara nativa; JS nunca envía la luminancia. */
class TareaFotoService(private val db: AppDatabase, private val repo: DaySnapshotRepository) {

  suspend fun completar(tareaId: String, medicion: MedicionLuz): ResultadoFoto {
    val dia = repo.resolverDia()
    val tarea = tareaFoto(tareaId, dia.fecha.toString())
    if (tarea.estado == EstadoTarea.VERIFICADA) return ResultadoFoto.VERIFICADA
    val evidencia = TareaEvidencia.evidencia(tarea).put("luminancia", medicion.luminanciaMedia)
    val ahora = dia.ahora.wallMs
    if (!EvaluadorLuz.suficiente(medicion)) {
      TareaEvidencia.guardar(db, repo, tarea, tarea.estado, evidencia.put(TareaEvidencia.CLAVE_FALLO, ahora), ahora)
      return ResultadoFoto.BAJA_LUZ
    }
    TareaEvidencia.guardar(db, repo, tarea, EstadoTarea.VERIFICADA, evidencia.put("metodo", "FOTO"), ahora)
    return ResultadoFoto.VERIFICADA
  }

  suspend fun alternativa(tareaId: String, texto: String): ResultadoFoto {
    val dia = repo.resolverDia()
    val tarea = tareaFoto(tareaId, dia.fecha.toString())
    if (tarea.estado == EstadoTarea.VERIFICADA) return ResultadoFoto.VERIFICADA
    TareaEvidencia.alternativa(db, repo, tarea, texto, dia.ahora.wallMs, "una foto con poca luz")
    return ResultadoFoto.PENDIENTE_VALIDACION_TECNICA
  }

  private suspend fun tareaFoto(tareaId: String, fecha: String) =
      TareaEvidencia.deHoy(db, tareaId, fecha).also {
        if (it.tipoValidacion != TipoValidacion.FOTO) throw ReglaException.regla("Esta tarea se valida con ${it.tipoValidacion}")
      }
}
