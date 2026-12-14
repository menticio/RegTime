package com.regtime.domain.contexto

import com.regtime.core.time.Franja
import com.regtime.data.db.entities.TipoContextoZona.CASA
import com.regtime.data.db.entities.TipoContextoZona.EMPRESA
import com.regtime.domain.gatekeeper.Contexto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ContextoDeriverTest {
  private val h = 60 * 60_000L

  private fun derivar(s: Senales, ahora: Long = 10 * h, laboral: Boolean = true, franjaSalida: Franja = Franja.MANANA) =
      ContextoDeriver.derivar(s, ahora, laboral) { franjaSalida }

  @Test
  fun `el wifi manda sobre la geocerca`() {
    assertEquals(Contexto.EMPRESA, derivar(Senales(EMPRESA, setOf(CASA), null)))
    assertEquals(Contexto.CASA, derivar(Senales(null, setOf(CASA), null)))
  }

  @Test
  fun `geocercas de tipos distintos a la vez no asumen zona`() {
    assertEquals(Contexto.DESCONOCIDO, derivar(Senales(null, setOf(CASA, EMPRESA), null)))
  }

  @Test
  fun `transito solo tras salir de una zona en dia laboral, franja de traslado y menos de 3 h`() {
    val salida = Salida(CASA, 9 * h)
    assertEquals(Contexto.TRANSITO, derivar(Senales(null, emptySet(), salida)))
    assertEquals(Contexto.TRANSITO, derivar(Senales(null, emptySet(), salida), ahora = 12 * h))
    assertEquals(Contexto.DESCONOCIDO, derivar(Senales(null, emptySet(), salida), ahora = 12 * h + 1))
    assertEquals(Contexto.DESCONOCIDO, derivar(Senales(null, emptySet(), salida), laboral = false))
    assertEquals(Contexto.DESCONOCIDO, derivar(Senales(null, emptySet(), salida), franjaSalida = Franja.DESCANSO))
    assertEquals(Contexto.DESCONOCIDO, derivar(Senales(null, emptySet(), null)))
  }

  @Test
  fun `ssid ilegible, desconocido o ambiguo no es ninguna zona`() {
    val redes = mapOf("Casa5G" to setOf(CASA), "Compartida" to setOf(CASA, EMPRESA))
    assertEquals("Casa5G", ContextoDeriver.normalizarSsid("\"Casa5G\""))
    assertNull(ContextoDeriver.normalizarSsid("<unknown ssid>"))
    assertNull(ContextoDeriver.normalizarSsid("\"\""))
    assertEquals(CASA, ContextoDeriver.tipoDeSsid("Casa5G", redes))
    assertNull(ContextoDeriver.tipoDeSsid("Compartida", redes))
    assertNull(ContextoDeriver.tipoDeSsid("Cafe", redes))
    assertNull(ContextoDeriver.tipoDeSsid(null, redes))
  }
}
