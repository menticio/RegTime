package com.regtime.core.time

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** Franja horaria derivada del perfil (Documentation/flujo_estado/contexto-geografico-horario.md). */
enum class Franja {
  MANANA,
  JORNADA,
  TARDE_NOCHE,
  DESCANSO,
}

/** Horario de un perfil: lo único que el reloj necesita saber de él. */
data class Horario(
    val horaDespertar: LocalTime,
    val horaLimiteNoche: LocalTime,
    val jornadaInicio: LocalTime? = null,
    val jornadaFin: LocalTime? = null,
    val ocioInicio: LocalTime? = null,
    val ocioFin: LocalTime? = null,
)

/** Bitmask de días: L=1, M=2, X=4, J=8, V=16, S=32, D=64. */
object DiasSemana {
  const val TODOS = 127

  fun bit(day: DayOfWeek): Int = 1 shl (day.value - 1)

  fun contiene(mask: Int, day: DayOfWeek): Boolean = mask and bit(day) != 0
}

/**
 * Cálculo del día lógico y la franja horaria (RN-07). Funciones puras.
 *
 * El día lógico D empieza a la hora de despertar del perfil de D y dura hasta la hora de despertar
 * del día siguiente. Para evitar la dependencia circular "el día depende del perfil y el perfil
 * depende del día", se toma como candidato la fecha de calendario: si la hora local ya pasó el
 * despertar del perfil de esa fecha, el día lógico es esa fecha; si no, sigue siendo el anterior.
 *
 * Todas las fronteras se comparan como minutos transcurridos desde el despertar (0..1439), así
 * que una hora límite de 23:00 o de 00:30 funcionan igual.
 */
object DayClock {
  private const val MINUTOS_DIA = 24 * 60
  private val MEDIODIA: LocalTime = LocalTime.NOON

  fun localDateTime(wallMs: Long, zone: ZoneId): ZonedDateTime = Instant.ofEpochMilli(wallMs).atZone(zone)

  /** @param horarioDe horario efectivo de cada fecha de calendario. */
  fun fechaLogica(wallMs: Long, zone: ZoneId, horarioDe: (LocalDate) -> Horario): LocalDate {
    val local = localDateTime(wallMs, zone)
    val candidata = local.toLocalDate()
    return if (local.toLocalTime() >= horarioDe(candidata).horaDespertar) candidata else candidata.minusDays(1)
  }

  /** Minutos transcurridos desde el despertar, en [0, 1440). */
  fun minutosDesdeDespertar(hora: LocalTime, horario: Horario): Int =
      Math.floorMod(minutos(hora) - minutos(horario.horaDespertar), MINUTOS_DIA)

  fun franja(hora: LocalTime, horario: Horario): Franja {
    val t = minutosDesdeDespertar(hora, horario)
    val limite = offset(horario.horaLimiteNoche, horario)
    if (limite == 0 || t >= limite) return Franja.DESCANSO

    val inicio = horario.jornadaInicio
    val fin = horario.jornadaFin
    if (inicio == null || fin == null) {
      return if (t < offset(MEDIODIA, horario).coerceAtMost(limite)) Franja.MANANA else Franja.TARDE_NOCHE
    }
    val ji = offset(inicio, horario)
    val jf = offset(fin, horario).coerceAtMost(limite)
    return when {
      t < ji -> Franja.MANANA
      t < jf -> Franja.JORNADA
      else -> Franja.TARDE_NOCHE
    }
  }

  /** Minutos que faltan para la hora límite nocturna (negativo si ya pasó, dentro del día lógico). */
  fun minutosHastaLimiteNoche(hora: LocalTime, horario: Horario): Int =
      offset(horario.horaLimiteNoche, horario) - minutosDesdeDespertar(hora, horario)

  /** Sin ventana configurada no hay restricción horaria de ocio. Admite ventanas que cruzan medianoche. */
  fun dentroVentanaOcio(hora: LocalTime, horario: Horario): Boolean {
    val inicio = horario.ocioInicio ?: return true
    val fin = horario.ocioFin ?: return true
    val t = minutosDesdeDespertar(hora, horario)
    val i = offset(inicio, horario)
    val f = offset(fin, horario)
    return if (i <= f) t in i until f else t >= i || t < f
  }

  /**
   * Instante (epoch ms) de la hora límite nocturna del día lógico [fecha]. Si la hora límite es
   * anterior al despertar (ej. 00:30), cae en la fecha de calendario siguiente.
   */
  fun instanteLimiteNoche(fecha: LocalDate, horario: Horario, zone: ZoneId): Long {
    val dia = if (horario.horaLimiteNoche > horario.horaDespertar) fecha else fecha.plusDays(1)
    return dia.atTime(horario.horaLimiteNoche).atZone(zone).toInstant().toEpochMilli()
  }

  private fun offset(hora: LocalTime, horario: Horario): Int = minutosDesdeDespertar(hora, horario)

  private fun minutos(hora: LocalTime): Int = hora.hour * 60 + hora.minute
}
