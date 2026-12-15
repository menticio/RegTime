package com.regtime.domain.foto

/**
 * Medición de luz de una foto en vivo. Solo viajan estos números: ningún fotograma se escribe a
 * disco, se registra ni se transmite (RNF-03).
 */
data class MedicionLuz(
    /** Luma media (canal Y), 0–255. */
    val luminanciaMedia: Double,
    /** Fotogramas promediados. */
    val fotogramas: Int,
)

/** RF-07 y A-13: FOTO = foto en vivo + luminancia suficiente. Sin clasificación semántica en el MVP. */
object EvaluadorLuz {
  /**
   * Luma media mínima. La exposición automática aclara una habitación con una lámpara muy por
   * encima de este valor; por debajo queda una escena casi negra (luz apagada o lente tapada).
   */
  const val LUMINANCIA_MINIMA = 50.0

  /** Fotogramas que se promedian al pulsar «Tomar foto». */
  const val FOTOGRAMAS = 5

  fun suficiente(m: MedicionLuz): Boolean = m.fotogramas > 0 && m.luminanciaMedia >= LUMINANCIA_MINIMA

  /**
   * Media del plano Y (YUV_420_888) muestreando una cuadrícula cada [paso] píxeles. Respeta
   * rowStride y pixelStride; los bytes se leen sin signo.
   */
  fun mediaY(datos: ByteArray, ancho: Int, alto: Int, filaStride: Int, pixelStride: Int, paso: Int = 8): Double {
    require(ancho > 0 && alto > 0 && paso > 0)
    var suma = 0L
    var n = 0
    var y = 0
    while (y < alto) {
      var x = 0
      while (x < ancho) {
        val i = y * filaStride + x * pixelStride
        if (i < datos.size) {
          suma += datos[i].toInt() and 0xFF
          n++
        }
        x += paso
      }
      y += paso
    }
    return if (n == 0) 0.0 else suma.toDouble() / n
  }
}
