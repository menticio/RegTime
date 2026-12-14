package com.regtime.domain.focus

import com.regtime.core.time.TimePoint
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FocusCalcTest {
  private fun ahora(wall: Long, elapsed: Long, boot: Int = 1) = TimePoint(wall, elapsed, boot, ZoneOffset.UTC)

  @Test
  fun `suma solo intervalos validos y el abierto del mismo arranque`() {
    val tramos =
        listOf(
            Tramo(0, 0, 1, finElapsed = 600_000, valido = true),
            Tramo(700_000, 700_000, 1, finElapsed = 800_000, valido = false),
            Tramo(900_000, 900_000, 1, finElapsed = null, valido = true),
        )
    assertEquals(600 + 120, FocusCalc.segundosValidos(tramos, ahora(1_020_000, 1_020_000)))
  }

  @Test
  fun `un intervalo abierto de otro arranque no cuenta hasta reconciliarse`() {
    val tramos = listOf(Tramo(0, 0, bootCount = 1, finElapsed = null, valido = true))
    assertEquals(0, FocusCalc.segundosValidos(tramos, ahora(600_000, 10_000, boot = 2)))
  }

  @Test
  fun `el cierre conservador corta en el ultimo latido`() {
    val t = Tramo(inicioWall = 1_000, inicioElapsed = 50_000, bootCount = 1, finElapsed = null, valido = true)
    assertEquals(50_000 + 300_000, FocusCalc.finConservador(t, latidoWall = 301_000, ahora(900_000, 950_000)))
  }

  @Test
  fun `adelantar el reloj de pared no suma tiempo en el mismo arranque`() {
    val t = Tramo(inicioWall = 0, inicioElapsed = 0, bootCount = 1, finElapsed = null, valido = true)
    // Latido con la pared adelantada 2 h, pero solo pasaron 10 min de monotónico.
    val fin = FocusCalc.finConservador(t, latidoWall = 7_200_000, ahora(7_300_000, 600_000))
    assertEquals(600_000, fin)
  }

  @Test
  fun `abandono tras 30 minutos sin latido`() {
    assertFalse(FocusCalc.abandonada(0, ahora(30 * 60_000L, 0)))
    assertTrue(FocusCalc.abandonada(0, ahora(30 * 60_000L + 1, 0)))
  }
}
