package com.regtime.domain.strikes

import com.regtime.core.time.TimePoint
import com.regtime.data.db.entities.AlcanceBloqueo
import com.regtime.data.db.entities.StrikeEntity
import com.regtime.data.db.entities.SyncMeta
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReglasStrikeTest {
  private val zona = ZoneId.of("America/Bogota")
  private val min = 60_000L

  private fun ahora(wall: Long, elapsed: Long = wall, boot: Int = 1) = TimePoint(wall, elapsed, boot, zona)

  private fun strike(n: Int, ciclo: Int = 1, en: Long, alcance: AlcanceBloqueo? = null, hasta: Long? = null) =
      StrikeEntity(
          "s$ciclo-$n", LocalDate.of(2026, 12, 15), ciclo, n, "com.x", 0.9, en, alcance, hasta, hasta, if (hasta != null) 1 else null,
          sync = SyncMeta.new(en))

  @Test
  fun `el primer ciclo advierte dos veces y enfria al tercero`() {
    assertEquals(SiguienteStrike(1, 1, null), ReglasStrike.siguiente(emptyList(), ahora(0)))
    assertEquals(SiguienteStrike(1, 2, null), ReglasStrike.siguiente(listOf(strike(1, en = 0)), ahora(min)))
    assertEquals(
        SiguienteStrike(1, 3, AlcanceBloqueo.ENFRIAMIENTO),
        ReglasStrike.siguiente(listOf(strike(1, en = 0), strike(2, en = min)), ahora(2 * min)))
  }

  @Test
  fun `tras el enfriamiento la primera deteccion bloquea el resto del dia`() {
    val dia = listOf(strike(1, en = 0), strike(2, en = min), strike(3, en = 2 * min, alcance = AlcanceBloqueo.ENFRIAMIENTO, hasta = 32 * min))
    assertEquals(SiguienteStrike(2, 1, AlcanceBloqueo.EXTENDIDO_DIA), ReglasStrike.siguiente(dia, ahora(40 * min)))
  }

  @Test
  fun `una deteccion con el bloqueo vigente lo extiende al dia`() {
    val dia = listOf(strike(1, en = 0), strike(2, en = min), strike(3, en = 2 * min, alcance = AlcanceBloqueo.ENFRIAMIENTO, hasta = 32 * min))
    assertEquals(SiguienteStrike(1, 3, AlcanceBloqueo.EXTENDIDO_DIA), ReglasStrike.siguiente(dia, ahora(10 * min)))
  }

  @Test
  fun `el bloqueo dura mientras falte el plazo de pared o el monotonico`() {
    val s = strike(3, en = 0, alcance = AlcanceBloqueo.ENFRIAMIENTO, hasta = 30 * min)
    // Adelantar la hora del sistema no lo acorta: el monotónico sigue pendiente.
    assertEquals(s, ReglasStrike.bloqueoVigente(listOf(s), ahora(wall = 45 * min, elapsed = 10 * min)))
    // Atrasarla tampoco: el de pared sigue pendiente.
    assertEquals(s, ReglasStrike.bloqueoVigente(listOf(s), ahora(wall = 10 * min, elapsed = 45 * min)))
    assertNull(ReglasStrike.bloqueoVigente(listOf(s), ahora(wall = 31 * min, elapsed = 31 * min)))
    // Tras reiniciar el teléfono solo cuenta el de pared.
    assertNull(ReglasStrike.bloqueoVigente(listOf(s), ahora(wall = 31 * min, elapsed = 1 * min, boot = 2)))
  }

  @Test
  fun `las advertencias no bloquean`() {
    assertNull(ReglasStrike.bloqueoVigente(listOf(strike(1, en = 0), strike(2, en = min)), ahora(2 * min)))
  }
}
