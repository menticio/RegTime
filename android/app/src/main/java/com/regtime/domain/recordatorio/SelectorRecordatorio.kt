package com.regtime.domain.recordatorio

import com.regtime.core.time.Franja
import com.regtime.data.db.entities.CategoriaTarea
import com.regtime.data.db.entities.TareaEntity
import com.regtime.domain.gatekeeper.EstadoTarea

/**
 * Elige qué obligación recordar (CU-06, RN-05). Puro: recibe tareas, último aviso por tarea y la hora.
 *
 * Anti-fatiga: cada tarea espera su intervalo desde su último aviso y, además, entre dos avisos
 * cualesquiera pasa al menos el mismo intervalo (un solo aviso por intervalo, no uno por tarea).
 */
object SelectorRecordatorio {

  private val FRANJAS = setOf(Franja.JORNADA, Franja.TARDE_NOCHE)
  private val ESTADOS = setOf(EstadoTarea.PENDIENTE, EstadoTarea.EN_PROGRESO, EstadoTarea.VENCIDA)

  fun elegir(
      tareas: List<TareaEntity>,
      ultimoAvisoPorTarea: Map<String, Long>,
      ahoraMs: Long,
      franja: Franja,
      intervaloMin: Int,
      focusActivo: Boolean,
  ): TareaEntity? {
    if (focusActivo || franja !in FRANJAS) return null
    val intervaloMs = intervaloMin * 60_000L
    val ultimoGlobal = ultimoAvisoPorTarea.values.maxOrNull()
    if (ultimoGlobal != null && ahoraMs - ultimoGlobal < intervaloMs) return null

    return tareas
        .filter { it.categoria == CategoriaTarea.EMPRESA && it.estado in ESTADOS && it.sync.deletedAt == null }
        .filter { t -> ultimoAvisoPorTarea[t.id]?.let { ahoraMs - it >= intervaloMs } ?: true }
        .sortedWith(
            compareByDescending<TareaEntity> { it.esCritica && it.estado == EstadoTarea.VENCIDA }
                .thenBy { it.horaLimite ?: Long.MAX_VALUE }
                .thenBy { ultimoAvisoPorTarea[it.id] ?: Long.MIN_VALUE }
                .thenBy { it.id })
        .firstOrNull()
  }
}
