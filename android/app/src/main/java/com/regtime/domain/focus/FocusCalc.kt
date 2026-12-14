package com.regtime.domain.focus

import com.regtime.core.time.TimePoint

/** Tramo continuo de foco (fila de intervalos_foco) en los términos que necesita el cálculo. */
data class Tramo(
    val inicioWall: Long,
    val inicioElapsed: Long,
    val bootCount: Int,
    /** null = abierto. */
    val finElapsed: Long?,
    val valido: Boolean,
)

/**
 * Cálculo puro del tiempo de foco (Documentation/flujo_estado/focus-timer.md §3). El tiempo sale
 * siempre de los intervalos persistidos medidos con reloj monotónico: si el proceso muere, no se
 * pierde ni se inventa.
 */
object FocusCalc {

  /** CU-04 FA-02: una sesión que no se retoma en 30 min tras morir el proceso queda abandonada. */
  const val ABANDONO_MS = 30 * 60_000L

  fun duracionMs(t: Tramo, ahora: TimePoint): Long =
      when {
        t.finElapsed != null -> (t.finElapsed - t.inicioElapsed).coerceAtLeast(0)
        // Abierto en este arranque: el monotónico es comparable.
        t.bootCount == ahora.bootCount -> (ahora.elapsedMs - t.inicioElapsed).coerceAtLeast(0)
        // Abierto en otro arranque: no cuenta hasta que la reconciliación lo cierre.
        else -> 0
      }

  fun segundosValidos(tramos: List<Tramo>, ahora: TimePoint): Long =
      tramos.filter { it.valido }.sumOf { duracionMs(it, ahora) } / 1000

  /**
   * fin_elapsed conservador para un tramo abierto que dejó un proceso muerto: solo cuenta hasta el
   * último latido persistido. En el mismo arranque además se acota con el monotónico, así que adelantar
   * el reloj de pared no suma tiempo.
   */
  fun finConservador(t: Tramo, latidoWall: Long, ahora: TimePoint): Long {
    val porPared = (latidoWall - t.inicioWall).coerceAtLeast(0)
    val duracion =
        if (t.bootCount == ahora.bootCount) minOf(porPared, (ahora.elapsedMs - t.inicioElapsed).coerceAtLeast(0))
        else porPared
    return t.inicioElapsed + duracion
  }

  fun abandonada(latidoWall: Long, ahora: TimePoint): Boolean = ahora.wallMs - latidoWall > ABANDONO_MS
}
