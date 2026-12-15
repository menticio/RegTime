package com.regtime.domain.metricas

import org.junit.Assert.assertEquals
import org.junit.Test

class TiempoUsoTest {
  private val min = 60_000L
  private val ocio = setOf("com.juego")

  @Test
  fun `suma los tramos en primer plano de las apps pedidas`() {
    val eventos =
        listOf(
            EventoUso("com.juego", true, 10 * min),
            EventoUso("com.juego", false, 25 * min),
            EventoUso("com.chat", true, 25 * min),
            EventoUso("com.chat", false, 40 * min),
            EventoUso("com.juego", true, 50 * min),
            EventoUso("com.juego", false, 55 * min),
        )
    assertEquals(20 * min, TiempoUso.milisegundos(eventos, ocio, 0, 100 * min))
  }

  @Test
  fun `recorta los tramos que cruzan los bordes del rango`() {
    // Abierta antes del inicio (solo llega el cierre) y aún abierta al final.
    val eventos = listOf(EventoUso("com.juego", false, 15 * min), EventoUso("com.juego", true, 90 * min))
    assertEquals(5 * min + 10 * min, TiempoUso.milisegundos(eventos, ocio, 10 * min, 100 * min))
  }

  @Test
  fun `ignora aperturas repetidas y rangos vacios`() {
    val eventos =
        listOf(EventoUso("com.juego", true, 0), EventoUso("com.juego", true, 5 * min), EventoUso("com.juego", false, 10 * min))
    assertEquals(10 * min, TiempoUso.milisegundos(eventos, ocio, 0, 60 * min))
    assertEquals(0, TiempoUso.milisegundos(eventos, ocio, 60 * min, 60 * min))
  }
}
