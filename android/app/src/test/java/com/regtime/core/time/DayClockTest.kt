package com.regtime.core.time

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DayClockTest {
  private val zone = ZoneId.of("America/Bogota")

  private val laboral =
      Horario(
          horaDespertar = LocalTime.of(4, 0),
          horaLimiteNoche = LocalTime.of(23, 0),
          jornadaInicio = LocalTime.of(8, 0),
          jornadaFin = LocalTime.of(17, 0),
          ocioInicio = LocalTime.of(19, 0),
          ocioFin = LocalTime.of(22, 0),
      )
  private val finDeSemana =
      Horario(horaDespertar = LocalTime.of(7, 0), horaLimiteNoche = LocalTime.of(23, 0))

  /** Lunes 2026-12-14 … viernes laboral; sábado y domingo con despertar a las 07:00. */
  private val horarioDe: (LocalDate) -> Horario = { d ->
    if (d.dayOfWeek == DayOfWeek.SATURDAY || d.dayOfWeek == DayOfWeek.SUNDAY) finDeSemana else laboral
  }

  private fun ms(y: Int, mo: Int, d: Int, h: Int, mi: Int) =
      LocalDateTime.of(y, mo, d, h, mi).atZone(zone).toInstant().toEpochMilli()

  @Test
  fun `antes del despertar pertenece al dia logico anterior`() {
    assertEquals(LocalDate.of(2026, 12, 14), DayClock.fechaLogica(ms(2026, 12, 15, 0, 30), zone, horarioDe))
    assertEquals(LocalDate.of(2026, 12, 14), DayClock.fechaLogica(ms(2026, 12, 15, 3, 59), zone, horarioDe))
  }

  @Test
  fun `el despertar abre el nuevo dia logico`() {
    assertEquals(LocalDate.of(2026, 12, 15), DayClock.fechaLogica(ms(2026, 12, 15, 4, 0), zone, horarioDe))
    assertEquals(LocalDate.of(2026, 12, 14), DayClock.fechaLogica(ms(2026, 12, 14, 23, 59), zone, horarioDe))
  }

  @Test
  fun `el sabado usa el despertar del perfil de fin de semana`() {
    // Sábado 2026-12-19 a las 05:00: aún no son las 07:00 → sigue el viernes.
    assertEquals(LocalDate.of(2026, 12, 18), DayClock.fechaLogica(ms(2026, 12, 19, 5, 0), zone, horarioDe))
    assertEquals(LocalDate.of(2026, 12, 19), DayClock.fechaLogica(ms(2026, 12, 19, 7, 0), zone, horarioDe))
  }

  @Test
  fun `franjas del perfil laboral`() {
    assertEquals(Franja.MANANA, DayClock.franja(LocalTime.of(4, 0), laboral))
    assertEquals(Franja.MANANA, DayClock.franja(LocalTime.of(7, 59), laboral))
    assertEquals(Franja.JORNADA, DayClock.franja(LocalTime.of(8, 0), laboral))
    assertEquals(Franja.TARDE_NOCHE, DayClock.franja(LocalTime.of(17, 0), laboral))
    assertEquals(Franja.DESCANSO, DayClock.franja(LocalTime.of(23, 0), laboral))
    assertEquals(Franja.DESCANSO, DayClock.franja(LocalTime.of(2, 0), laboral))
  }

  @Test
  fun `sin jornada la manana termina al mediodia`() {
    assertEquals(Franja.MANANA, DayClock.franja(LocalTime.of(11, 59), finDeSemana))
    assertEquals(Franja.TARDE_NOCHE, DayClock.franja(LocalTime.of(12, 0), finDeSemana))
  }

  @Test
  fun `hora limite despues de medianoche`() {
    val trasnochador = Horario(horaDespertar = LocalTime.of(6, 0), horaLimiteNoche = LocalTime.of(0, 30))
    assertEquals(Franja.TARDE_NOCHE, DayClock.franja(LocalTime.of(0, 15), trasnochador))
    assertEquals(Franja.DESCANSO, DayClock.franja(LocalTime.of(0, 30), trasnochador))
    assertEquals(
        ms(2026, 12, 15, 0, 30),
        DayClock.instanteLimiteNoche(LocalDate.of(2026, 12, 14), trasnochador, zone))
  }

  @Test
  fun `minutos hasta la hora limite`() {
    assertEquals(45, DayClock.minutosHastaLimiteNoche(LocalTime.of(22, 15), laboral))
    assertEquals(-60, DayClock.minutosHastaLimiteNoche(LocalTime.of(0, 0), laboral))
  }

  @Test
  fun `ventana de ocio normal y cruzando medianoche`() {
    assertFalse(DayClock.dentroVentanaOcio(LocalTime.of(18, 59), laboral))
    assertTrue(DayClock.dentroVentanaOcio(LocalTime.of(19, 0), laboral))
    assertFalse(DayClock.dentroVentanaOcio(LocalTime.of(22, 0), laboral))

    val nocturna = laboral.copy(ocioInicio = LocalTime.of(21, 0), ocioFin = LocalTime.of(1, 0))
    assertTrue(DayClock.dentroVentanaOcio(LocalTime.of(23, 30), nocturna))
    assertTrue(DayClock.dentroVentanaOcio(LocalTime.of(0, 30), nocturna))
    assertFalse(DayClock.dentroVentanaOcio(LocalTime.of(1, 0), nocturna))
    assertTrue(DayClock.dentroVentanaOcio(LocalTime.of(12, 0), finDeSemana)) // sin ventana
  }

  @Test
  fun `bitmask de dias`() {
    val lunesAViernes = (1..5).sumOf { DiasSemana.bit(DayOfWeek.of(it)) }
    assertEquals(31, lunesAViernes)
    assertTrue(DiasSemana.contiene(lunesAViernes, DayOfWeek.FRIDAY))
    assertFalse(DiasSemana.contiene(lunesAViernes, DayOfWeek.SATURDAY))
  }
}
