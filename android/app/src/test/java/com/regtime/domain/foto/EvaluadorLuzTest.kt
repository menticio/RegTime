package com.regtime.domain.foto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EvaluadorLuzTest {

  @Test
  fun `promedia el plano Y leyendo los bytes sin signo`() {
    val datos = ByteArray(16) { 200.toByte() }
    assertEquals(200.0, EvaluadorLuz.mediaY(datos, 4, 4, filaStride = 4, pixelStride = 1, paso = 1), 0.001)
  }

  @Test
  fun `respeta el relleno de fila y el pixelStride`() {
    // 2x2 con pixelStride 2 y 2 bytes de relleno por fila: solo cuentan los índices 0, 2, 6, 8.
    val datos = ByteArray(12)
    listOf(0, 2, 6, 8).forEach { datos[it] = 100 }
    datos[1] = 255.toByte()
    datos[4] = 255.toByte()
    assertEquals(100.0, EvaluadorLuz.mediaY(datos, 2, 2, filaStride = 6, pixelStride = 2, paso = 1), 0.001)
  }

  @Test
  fun `la luz es suficiente desde el umbral y con al menos un fotograma`() {
    assertTrue(EvaluadorLuz.suficiente(MedicionLuz(EvaluadorLuz.LUMINANCIA_MINIMA, 5)))
    assertFalse(EvaluadorLuz.suficiente(MedicionLuz(EvaluadorLuz.LUMINANCIA_MINIMA - 0.1, 5)))
    assertFalse(EvaluadorLuz.suficiente(MedicionLuz(200.0, 0)))
  }
}
