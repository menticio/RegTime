package com.regtime.core.time

import java.time.ZoneId
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeadlineTest {
  private val zone = ZoneId.of("UTC")
  private val start = TimePoint(wallMs = 1_000_000, elapsedMs = 50_000, bootCount = 3, zone = zone)
  private val deadline = Deadline.after(start, durationMs = 30 * 60_000L)

  @Test
  fun `sigue activo antes de cumplirse ambos relojes`() {
    assertTrue(deadline.isActiveAt(start.copy(wallMs = start.wallMs + 60_000, elapsedMs = start.elapsedMs + 60_000)))
  }

  @Test
  fun `adelantar la hora del sistema no lo termina`() {
    val manipulado = start.copy(wallMs = start.wallMs + 24 * 3_600_000L, elapsedMs = start.elapsedMs + 60_000)
    assertTrue(deadline.isActiveAt(manipulado))
  }

  @Test
  fun `vence cuando se cumplen ambos relojes`() {
    val fin = 30 * 60_000L
    assertFalse(deadline.isActiveAt(start.copy(wallMs = start.wallMs + fin, elapsedMs = start.elapsedMs + fin)))
  }

  @Test
  fun `tras un reinicio solo cuenta el reloj de pared`() {
    val reiniciado = TimePoint(wallMs = start.wallMs + 60_000, elapsedMs = 1_000, bootCount = 4, zone = zone)
    assertTrue(deadline.isActiveAt(reiniciado))
    assertFalse(deadline.isActiveAt(reiniciado.copy(wallMs = start.wallMs + 31 * 60_000L)))
  }
}
