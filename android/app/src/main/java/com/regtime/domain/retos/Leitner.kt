package com.regtime.domain.retos

import com.regtime.data.db.entities.RetoInglesEntity
import kotlin.random.Random

/** Resultado de un término en un reto, para la repetición espaciada. */
enum class ResultadoTermino {
  /** Acierto al primer intento: sube de caja. */
  ACIERTO,
  /** Acierto tras la pista: se queda en su caja. */
  ACIERTO_CON_PISTA,
  /** Primer fallo: queda para repasar de inmediato si el reto se abandona. */
  PRIMER_FALLO,
  /** Segundo fallo: vuelve a la caja 1. */
  FALLO,
}

/** Repetición espaciada simple con 5 cajas (Documentation/07 §4, Fase 4). Funciones puras. */
object Leitner {
  const val CAJAS = 5

  private const val MIN = 60_000L
  private const val DIA = 24 * 60 * MIN

  /** Intervalo hasta la próxima práctica según la caja (índice = caja − 1). */
  val INTERVALO_MS = longArrayOf(10 * MIN, DIA, 3 * DIA, 7 * DIA, 14 * DIA)

  fun registrar(reto: RetoInglesEntity, resultado: ResultadoTermino, ahoraMs: Long): RetoInglesEntity {
    val caja =
        when (resultado) {
          ResultadoTermino.ACIERTO -> minOf(reto.caja + 1, CAJAS)
          ResultadoTermino.ACIERTO_CON_PISTA, ResultadoTermino.PRIMER_FALLO -> reto.caja
          ResultadoTermino.FALLO -> 1
        }.coerceIn(1, CAJAS)
    val acierto = resultado == ResultadoTermino.ACIERTO || resultado == ResultadoTermino.ACIERTO_CON_PISTA
    return reto.copy(
        caja = caja,
        proximaPracticaEn = if (resultado == ResultadoTermino.PRIMER_FALLO) ahoraMs else ahoraMs + INTERVALO_MS[caja - 1],
        aciertos = reto.aciertos + if (acierto) 1 else 0,
        intentos = reto.intentos + 1,
        ultimaPracticaEn = ahoraMs,
        sync = reto.sync.touch(ahoraMs),
    )
  }

  /**
   * Orden: vencidos (caja más baja y más atrasados primero), luego nuevos (al azar), luego el de
   * práctica más próxima. [excluir] evita repetir el término recién mostrado.
   */
  fun elegir(retos: List<RetoInglesEntity>, ahoraMs: Long, excluir: Set<String>, random: Random): RetoInglesEntity? {
    val candidatos = retos.filter { it.id !in excluir }.ifEmpty { retos }
    candidatos
        .filter { it.proximaPracticaEn != null && it.proximaPracticaEn <= ahoraMs }
        .minWithOrNull(compareBy({ it.caja }, { it.proximaPracticaEn }))
        ?.let { return it }
    val nuevos = candidatos.filter { it.proximaPracticaEn == null }
    if (nuevos.isNotEmpty()) return nuevos.random(random)
    return candidatos.minByOrNull { it.proximaPracticaEn ?: Long.MAX_VALUE }
  }
}
