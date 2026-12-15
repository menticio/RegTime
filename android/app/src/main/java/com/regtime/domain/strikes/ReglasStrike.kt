package com.regtime.domain.strikes

import com.regtime.core.time.Deadline
import com.regtime.core.time.TimePoint
import com.regtime.data.db.entities.AlcanceBloqueo
import com.regtime.data.db.entities.StrikeEntity

/** Lo que corresponde a una nueva detección. */
data class SiguienteStrike(val ciclo: Int, val numero: Int, val alcance: AlcanceBloqueo?)

/**
 * RN-04 y Documentation/flujo_estado/proteccion-visual.md. Funciones puras sobre los strikes del día
 * lógico (todo se reinicia al cambiar de día):
 * - Ciclo 1: strikes 1 y 2 = advertencia; el 3 = enfriamiento.
 * - Vencido el enfriamiento empieza otro ciclo con umbral 1: la primera detección bloquea hasta el
 *   fin del día lógico.
 * - Una detección con un bloqueo vigente (p. ej. en otra app de riesgo que no es de ocio) también
 *   pasa a bloqueo hasta el fin del día.
 */
object ReglasStrike {
  const val STRIKES_POR_CICLO = 3

  fun bloqueo(s: StrikeEntity): Deadline? {
    val hasta = s.bloqueadoHasta ?: return null
    return Deadline(hasta, s.bloqueadoHastaElapsed ?: hasta, s.bootCount ?: -1)
  }

  /** Strike del día con bloqueo aún vigente (el más reciente), o null. */
  fun bloqueoVigente(delDia: List<StrikeEntity>, ahora: TimePoint): StrikeEntity? =
      delDia.filter { it.alcance != null && bloqueo(it)?.isActiveAt(ahora) == true }.maxByOrNull { it.ocurridoEn }

  fun siguiente(delDia: List<StrikeEntity>, ahora: TimePoint): SiguienteStrike {
    val ultimo = delDia.maxWithOrNull(compareBy({ it.ocurridoEn }, { it.ciclo }, { it.numero }))
        ?: return SiguienteStrike(1, 1, null)
    if (bloqueoVigente(delDia, ahora) != null) {
      return SiguienteStrike(ultimo.ciclo, minOf(ultimo.numero + 1, STRIKES_POR_CICLO), AlcanceBloqueo.EXTENDIDO_DIA)
    }
    // El bloqueo del ciclo terminó: empieza otro con umbral 1.
    if (ultimo.alcance != null) return SiguienteStrike(ultimo.ciclo + 1, 1, AlcanceBloqueo.EXTENDIDO_DIA)
    if (ultimo.ciclo >= 2) return SiguienteStrike(ultimo.ciclo, minOf(ultimo.numero + 1, STRIKES_POR_CICLO), AlcanceBloqueo.EXTENDIDO_DIA)
    val numero = ultimo.numero + 1
    return SiguienteStrike(1, numero, if (numero >= STRIKES_POR_CICLO) AlcanceBloqueo.ENFRIAMIENTO else null)
  }
}
