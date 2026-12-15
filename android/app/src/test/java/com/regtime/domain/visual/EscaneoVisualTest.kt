package com.regtime.domain.visual

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EscaneoVisualTest {
  private fun gris(v: Int) = (0xFF shl 24) or (v shl 16) or (v shl 8) or v

  /** Degradado horizontal 9×8 desplazado por [corrimiento]. */
  private fun miniatura(corrimiento: Int = 0, invertir: Boolean = false) =
      IntArray(EscaneoVisual.HASH_ANCHO * EscaneoVisual.HASH_ALTO) { i ->
        val x = i % EscaneoVisual.HASH_ANCHO
        val y = i / EscaneoVisual.HASH_ANCHO
        val v = ((x * 25 + y * 3 + corrimiento) % 256)
        gris(if (invertir) 255 - v else v)
      }

  @Test
  fun `capturas iguales o casi iguales no se reevaluan`() {
    val a = EscaneoVisual.dHash(miniatura())
    assertEquals(0, EscaneoVisual.distancia(a, EscaneoVisual.dHash(miniatura())))
    assertTrue(EscaneoVisual.sinCambio(a, EscaneoVisual.dHash(miniatura(corrimiento = 2))))
    assertFalse(EscaneoVisual.sinCambio(null, a))
  }

  @Test
  fun `una captura distinta si se reevalua`() {
    val a = EscaneoVisual.dHash(miniatura())
    val b = EscaneoVisual.dHash(miniatura(invertir = true))
    assertTrue(EscaneoVisual.distancia(a, b) > EscaneoVisual.DISTANCIA_SIN_CAMBIO)
    assertFalse(EscaneoVisual.sinCambio(a, b))
  }

  @Test
  fun `normaliza la entrada segun el formato del modelo`() {
    val pixeles = intArrayOf((0xFF shl 24) or (255 shl 16) or (0 shl 8) or 51)
    assertArrayEquals(floatArrayOf(1f, 0f, 0.2f), EscaneoVisual.entradaFloat(pixeles, FormatoEntrada.FLOAT_0_1), 0.001f)
    assertArrayEquals(floatArrayOf(1f, -1f, -0.6f), EscaneoVisual.entradaFloat(pixeles, FormatoEntrada.FLOAT_MENOS1_1), 0.001f)
    assertArrayEquals(byteArrayOf(255.toByte(), 0, 51), EscaneoVisual.entradaUint8(pixeles))
  }

  @Test
  fun `la puntuacion suma las clases positivas o usa la salida unica`() {
    val config = ConfigModelo(FormatoEntrada.FLOAT_0_1, listOf(1, 3, 9))
    assertEquals(0.7f, EscaneoVisual.puntuacion(floatArrayOf(0.1f, 0.4f, 0.2f, 0.3f), config), 0.001f)
    assertEquals(1f, EscaneoVisual.puntuacion(floatArrayOf(0f, 0.8f, 0f, 0.9f), config), 0.001f)
    assertEquals(0.42f, EscaneoVisual.puntuacion(floatArrayOf(0.42f), config), 0.001f)
    assertEquals(0f, EscaneoVisual.puntuacion(floatArrayOf(), config), 0.001f)
  }

  @Test
  fun `en calor o con bateria baja captura cada 3 s`() {
    assertFalse(EscaneoVisual.enAhorro(false, 80))
    assertFalse(EscaneoVisual.enAhorro(false, null))
    assertTrue(EscaneoVisual.enAhorro(true, 80))
    assertTrue(EscaneoVisual.enAhorro(false, 14))
    assertFalse(EscaneoVisual.enAhorro(false, 15))
    assertEquals(1_500L, EscaneoVisual.intervaloMs(false))
    assertEquals(3_000L, EscaneoVisual.intervaloMs(true))
  }

  @Test
  fun `la configuracion desconocida cae a float 0-1`() {
    assertEquals(FormatoEntrada.FLOAT_MENOS1_1, EscaneoVisual.config("FLOAT_MENOS1_1", listOf(1)).formato)
    assertEquals(FormatoEntrada.FLOAT_0_1, EscaneoVisual.config("otro", emptyList()).formato)
  }
}
