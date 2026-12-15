package com.regtime.platform.visual

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.regtime.domain.visual.ConfigModelo
import com.regtime.domain.visual.EscaneoVisual
import com.regtime.domain.visual.FormatoEntrada
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import org.json.JSONObject
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter

/**
 * Clasificador de desnudez on-device con LiteRT (ADR-003). El modelo no viene en el repositorio
 * (licencia y precisión por validar): se instala como `assets/modelos/explicito.tflite` con su
 * `explicito.json`. Sin modelo, [disponible] es false y la protección visual no escanea.
 */
class ClasificadorVisual(private val context: Context) {
  companion object {
    private const val TAG = "ClasificadorVisual"
    const val MODELO = "modelos/explicito.tflite"
    const val CONFIG = "modelos/explicito.json"
    private const val HILOS = 2
  }

  private class Cargado(val interprete: Interpreter, val config: ConfigModelo, val ancho: Int, val alto: Int, val uint8: Boolean, val salidas: Int)

  private val cargado: Cargado? by lazy { cargar() }

  val disponible: Boolean
    get() = cargado != null

  /** Tamaño de entrada del modelo (ancho, alto); null sin modelo. */
  val entrada: Pair<Int, Int>?
    get() = cargado?.let { it.ancho to it.alto }

  /** [bitmap] ya escalado a [entrada]. Devuelve la puntuación 0–1. */
  @Synchronized
  fun puntuar(bitmap: Bitmap): Float {
    val m = cargado ?: return 0f
    val pixeles = IntArray(m.ancho * m.alto)
    bitmap.getPixels(pixeles, 0, m.ancho, 0, 0, m.ancho, m.alto)
    val entrada =
        if (m.uint8) {
          ByteBuffer.allocateDirect(pixeles.size * 3).order(ByteOrder.nativeOrder()).put(EscaneoVisual.entradaUint8(pixeles))
        } else {
          val datos = EscaneoVisual.entradaFloat(pixeles, m.config.formato)
          ByteBuffer.allocateDirect(datos.size * 4).order(ByteOrder.nativeOrder()).apply { asFloatBuffer().put(datos) }
        }
    entrada.rewind()
    val salida = Array(1) { FloatArray(m.salidas) }
    m.interprete.run(entrada, salida)
    return EscaneoVisual.puntuacion(salida[0], m.config)
  }

  private fun cargar(): Cargado? =
      try {
        val modelo = mapear() ?: return null
        val json = context.assets.open(CONFIG).bufferedReader().use { JSONObject(it.readText()) }
        val positivas = json.optJSONArray("clasesPositivas")?.let { a -> (0 until a.length()).map(a::getInt) } ?: emptyList()
        val interprete = Interpreter(modelo, Interpreter.Options().setNumThreads(HILOS))
        val forma = interprete.getInputTensor(0).shape() // [1, alto, ancho, 3]
        val uint8 = interprete.getInputTensor(0).dataType() == DataType.UINT8
        val config = EscaneoVisual.config(if (uint8) FormatoEntrada.UINT8.name else json.optString("entrada"), positivas)
        Cargado(interprete, config, forma[2], forma[1], uint8, interprete.getOutputTensor(0).shape().last())
      } catch (e: Exception) {
        Log.w(TAG, "Modelo visual no disponible: ${e.message}")
        null
      }

  private fun mapear(): MappedByteBuffer? {
    if (context.assets.list("modelos")?.contains("explicito.tflite") != true) return null
    // Requiere el asset sin comprimir (androidResources.noCompress "tflite").
    return context.assets.openFd(MODELO).use { fd ->
      FileInputStream(fd.fileDescriptor).channel.use { it.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength) }
    }
  }
}
