package com.regtime.core.time

import java.time.ZoneId

/**
 * Fuente de tiempo inyectable (RNF-09).
 *
 * - [nowWallMs]: reloj de pared (epoch ms UTC); el usuario puede cambiarlo.
 * - [elapsedMs]: reloj monotónico desde el arranque; no se puede manipular, se reinicia al reiniciar.
 * - [bootCount]: número de arranque; permite saber si dos lecturas monotónicas son comparables.
 */
interface Clock {
  fun nowWallMs(): Long

  fun elapsedMs(): Long

  fun bootCount(): Int

  fun zone(): ZoneId
}

/** Instante capturado una sola vez para que toda una evaluación use el mismo "ahora". */
data class TimePoint(val wallMs: Long, val elapsedMs: Long, val bootCount: Int, val zone: ZoneId) {
  companion object {
    fun from(clock: Clock) = TimePoint(clock.nowWallMs(), clock.elapsedMs(), clock.bootCount(), clock.zone())
  }
}

/**
 * Plazo medido con ambos relojes. Vence solo cuando se cumplen los dos (si son comparables):
 * cambiar la hora del sistema no lo acorta.
 */
data class Deadline(val wallMs: Long, val elapsedMs: Long, val bootCount: Int) {
  fun isActiveAt(now: TimePoint): Boolean {
    val wallPending = now.wallMs < wallMs
    // Tras un reinicio el reloj monotónico no es comparable: se usa solo el de pared.
    val elapsedPending = now.bootCount == bootCount && now.elapsedMs < elapsedMs
    return wallPending || elapsedPending
  }

  companion object {
    fun after(now: TimePoint, durationMs: Long) =
        Deadline(now.wallMs + durationMs, now.elapsedMs + durationMs, now.bootCount)
  }
}
