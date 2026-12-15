package com.regtime.platform.visual

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.os.BatteryManager
import android.os.PowerManager
import android.os.SystemClock
import android.view.Display
import com.regtime.domain.visual.EscaneoVisual
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/**
 * Escáner visual (CU-09, ADR-003, ADR-006): mientras una app de riesgo visual está en primer plano
 * con la pantalla encendida, captura con takeScreenshot() cada 1,5 s (3 s en ahorro), salta capturas
 * sin cambios (dHash) y puntúa el resto con el modelo local. El bitmap vive solo dentro de cada
 * iteración y se libera en finally: nunca se escribe a disco ni a logs.
 */
class VisualGuard(
    private val servicio: AccessibilityService,
    private val scope: CoroutineScope,
    private val clasificador: ClasificadorVisual,
    private val ajustes: AjustesVisuales,
    /** Se llama una vez por detección; el escaneo de esa app se detiene. */
    private val alDetectar: suspend (paquete: String, puntuacion: Float) -> Unit,
) {
  private val ejecutor = Executors.newSingleThreadExecutor()
  private var trabajo: Job? = null
  private var paquete: String? = null
  private var ultimoHash: Long? = null

  fun vigilar(pkg: String) {
    if (pkg == paquete && trabajo?.isActive == true) return
    detener()
    if (!clasificador.disponible) return
    paquete = pkg
    trabajo = scope.launch { bucle(pkg) }
  }

  fun detener() {
    trabajo?.cancel()
    trabajo = null
    paquete = null
    ultimoHash = null
  }

  fun cerrar() {
    detener()
    ejecutor.shutdown()
  }

  private suspend fun bucle(pkg: String) {
    val power = servicio.getSystemService(PowerManager::class.java)
    val bateria = servicio.getSystemService(BatteryManager::class.java)
    while (scope.isActive) {
      val ahorro =
          EscaneoVisual.enAhorro(
              power.currentThermalStatus >= PowerManager.THERMAL_STATUS_MODERATE,
              bateria?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it > 0 })
      if (ahorro) ajustes.contar(ahorro = true)
      if (power.isInteractive) {
        val puntuacion = capturarYPuntuar()
        if (puntuacion != null && puntuacion >= ajustes.umbral) {
          trabajo = null
          paquete = null
          ultimoHash = null
          alDetectar(pkg, puntuacion)
          return
        }
      }
      delay(EscaneoVisual.intervaloMs(ahorro))
    }
  }

  /** null = captura fallida (FLAG_SECURE, límite de frecuencia…) o sin cambios: sin strike (FA-03). */
  private suspend fun capturarYPuntuar(): Float? {
    val captura = capturar() ?: return null.also { ajustes.contar(fallida = true) }
    ajustes.contar(captura = true)
    return withContext(Dispatchers.Default) {
      var miniatura: Bitmap? = null
      var entrada: Bitmap? = null
      try {
        miniatura = Bitmap.createScaledBitmap(captura, EscaneoVisual.HASH_ANCHO, EscaneoVisual.HASH_ALTO, true)
        val pixeles = IntArray(EscaneoVisual.HASH_ANCHO * EscaneoVisual.HASH_ALTO)
        miniatura.getPixels(pixeles, 0, EscaneoVisual.HASH_ANCHO, 0, 0, EscaneoVisual.HASH_ANCHO, EscaneoVisual.HASH_ALTO)
        val hash = EscaneoVisual.dHash(pixeles)
        if (EscaneoVisual.sinCambio(ultimoHash, hash)) {
          ajustes.contar(sinCambio = true)
          return@withContext null
        }
        ultimoHash = hash
        val (ancho, alto) = clasificador.entrada ?: return@withContext null
        entrada = Bitmap.createScaledBitmap(captura, ancho, alto, true)
        val inicio = SystemClock.elapsedRealtime()
        val puntuacion = clasificador.puntuar(entrada)
        ajustes.contar(msInferencia = SystemClock.elapsedRealtime() - inicio)
        puntuacion
      } finally {
        entrada?.recycle()
        miniatura?.recycle()
        captura.recycle()
      }
    }
  }

  /** Copia por software de la captura (los bitmaps de hardware no permiten leer píxeles). */
  private suspend fun capturar(): Bitmap? = suspendCancellableCoroutine { cont ->
    servicio.takeScreenshot(
        Display.DEFAULT_DISPLAY,
        ejecutor,
        object : AccessibilityService.TakeScreenshotCallback {
          override fun onSuccess(resultado: AccessibilityService.ScreenshotResult) {
            val buffer = resultado.hardwareBuffer
            var hardware: Bitmap? = null
            val copia =
                try {
                  hardware = Bitmap.wrapHardwareBuffer(buffer, resultado.colorSpace)
                  hardware?.copy(Bitmap.Config.ARGB_8888, false)
                } catch (e: Exception) {
                  null
                } finally {
                  hardware?.recycle()
                  buffer.close()
                }
            if (cont.isActive) cont.resume(copia) else copia?.recycle()
          }

          override fun onFailure(codigo: Int) {
            if (cont.isActive) cont.resume(null)
          }
        })
  }
}
