package com.regtime.domain.visual

/** Cómo espera el modelo los píxeles RGB. */
enum class FormatoEntrada {
  /** float32 en [0, 1]. */
  FLOAT_0_1,
  /** float32 en [-1, 1] (MobileNet). */
  FLOAT_MENOS1_1,
  /** uint8 en [0, 255] (modelos cuantizados). */
  UINT8,
}

/**
 * Metadatos del modelo que acompañan al .tflite: formato de entrada y clases que cuentan como
 * contenido explícito (la puntuación es la suma de sus probabilidades). Con una sola salida, esa
 * salida es la puntuación.
 */
data class ConfigModelo(val formato: FormatoEntrada, val clasesPositivas: List<Int>)

/** Piezas puras del escaneo visual (CU-09, ADR-003). Sin Android: se prueban en la JVM. */
object EscaneoVisual {
  /** Umbral por defecto; configurable por el usuario (ADR-003). */
  const val UMBRAL_DEFECTO = 0.8f
  val UMBRALES = listOf(0.6f, 0.7f, 0.8f, 0.9f)

  /** CU-09: captura cada ≤ 1,5 s; con estado térmico ≥ moderado o batería < 15 %, cada 3 s. */
  const val INTERVALO_MS = 1_500L
  const val INTERVALO_AHORRO_MS = 3_000L
  const val BATERIA_BAJA = 15

  /** Distancia de Hamming bajo la cual dos capturas se consideran iguales (no se reevalúan). */
  const val DISTANCIA_SIN_CAMBIO = 2

  /** Miniatura para el hash: 9×8 en escala de grises. */
  const val HASH_ANCHO = 9
  const val HASH_ALTO = 8

  fun enAhorro(termicoModeradoOMas: Boolean, bateriaPorcentaje: Int?): Boolean =
      termicoModeradoOMas || (bateriaPorcentaje != null && bateriaPorcentaje in 0 until BATERIA_BAJA)

  fun intervaloMs(ahorro: Boolean): Long = if (ahorro) INTERVALO_AHORRO_MS else INTERVALO_MS

  fun gris(argb: Int): Int {
    val r = (argb shr 16) and 0xFF
    val g = (argb shr 8) and 0xFF
    val b = argb and 0xFF
    return (r * 299 + g * 587 + b * 114) / 1000
  }

  /**
   * dHash: compara cada píxel con su vecino derecho en una miniatura 9×8 → 64 bits. Capturas casi
   * iguales (scroll mínimo, video pausado) dan hashes a poca distancia.
   */
  fun dHash(pixelesArgb: IntArray): Long {
    require(pixelesArgb.size == HASH_ANCHO * HASH_ALTO) { "La miniatura debe ser ${HASH_ANCHO}x$HASH_ALTO" }
    var hash = 0L
    var bit = 0
    for (y in 0 until HASH_ALTO) {
      for (x in 0 until HASH_ANCHO - 1) {
        val izquierda = gris(pixelesArgb[y * HASH_ANCHO + x])
        val derecha = gris(pixelesArgb[y * HASH_ANCHO + x + 1])
        if (izquierda > derecha) hash = hash or (1L shl bit)
        bit++
      }
    }
    return hash
  }

  fun distancia(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)

  fun sinCambio(anterior: Long?, actual: Long): Boolean = anterior != null && distancia(anterior, actual) <= DISTANCIA_SIN_CAMBIO

  /** ARGB → RGB intercalado en float según [formato] (solo formatos float). */
  fun entradaFloat(pixelesArgb: IntArray, formato: FormatoEntrada): FloatArray {
    require(formato != FormatoEntrada.UINT8)
    val salida = FloatArray(pixelesArgb.size * 3)
    pixelesArgb.forEachIndexed { i, p ->
      val canales = intArrayOf((p shr 16) and 0xFF, (p shr 8) and 0xFF, p and 0xFF)
      for (c in 0..2) {
        salida[i * 3 + c] =
            if (formato == FormatoEntrada.FLOAT_0_1) canales[c] / 255f else canales[c] / 127.5f - 1f
      }
    }
    return salida
  }

  /** ARGB → RGB intercalado en bytes (uint8). */
  fun entradaUint8(pixelesArgb: IntArray): ByteArray {
    val salida = ByteArray(pixelesArgb.size * 3)
    pixelesArgb.forEachIndexed { i, p ->
      salida[i * 3] = ((p shr 16) and 0xFF).toByte()
      salida[i * 3 + 1] = ((p shr 8) and 0xFF).toByte()
      salida[i * 3 + 2] = (p and 0xFF).toByte()
    }
    return salida
  }

  /** Suma de las clases positivas (o la salida única), acotada a [0, 1]. */
  fun puntuacion(salida: FloatArray, config: ConfigModelo): Float {
    if (salida.isEmpty()) return 0f
    val valor = if (salida.size == 1) salida[0] else config.clasesPositivas.filter { it in salida.indices }.sumOf { salida[it].toDouble() }.toFloat()
    return valor.coerceIn(0f, 1f)
  }

  /** `{"entrada": "FLOAT_0_1", "clasesPositivas": [1, 3]}` ya leído como mapa simple. */
  fun config(entrada: String?, clasesPositivas: List<Int>): ConfigModelo =
      ConfigModelo(FormatoEntrada.entries.firstOrNull { it.name == entrada } ?: FormatoEntrada.FLOAT_0_1, clasesPositivas)
}
