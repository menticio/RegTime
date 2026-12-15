package com.regtime.platform.retos

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.regtime.domain.dia.ReglaException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Reto por VOZ (CU-08 FA-01): solo con reconocimiento en el dispositivo. Si el teléfono no lo
 * ofrece en inglés, la modalidad se oculta. El audio no sale del teléfono ni se guarda.
 */
object VozIngles {
  private const val IDIOMA = "en-US"
  private const val TIMEOUT_ESCUCHA_MS = 20_000L
  private const val TIMEOUT_SOPORTE_MS = 3_000L

  @Volatile private var disponibleCache: Boolean? = null

  /**
   * Android 13+: el paquete de inglés debe estar instalado en el dispositivo. Android 12: solo se
   * sabe si hay reconocedor local; si falta el idioma, escuchar falla y la UI ofrece otra modalidad.
   * Android 11 no tiene reconocedor local garantizado: VOZ queda oculta.
   */
  suspend fun disponible(ctx: Context): Boolean {
    disponibleCache?.let { return it }
    val r =
        when {
          Build.VERSION.SDK_INT < Build.VERSION_CODES.S -> false
          !SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx) -> false
          Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> idiomaInstalado(ctx)
          else -> true
        }
    disponibleCache = r
    return r
  }

  @RequiresApi(Build.VERSION_CODES.TIRAMISU)
  private suspend fun idiomaInstalado(ctx: Context): Boolean =
      withContext(Dispatchers.Main) {
        withTimeoutOrNull(TIMEOUT_SOPORTE_MS) {
          suspendCancellableCoroutine { cont ->
            val rec = SpeechRecognizer.createOnDeviceSpeechRecognizer(ctx)
            cont.invokeOnCancellation { ContextCompat.getMainExecutor(ctx).execute { rec.destroy() } }
            rec.checkRecognitionSupport(
                intent(),
                ContextCompat.getMainExecutor(ctx),
                object : RecognitionSupportCallback {
                  override fun onSupportResult(s: RecognitionSupport) {
                    rec.destroy()
                    if (cont.isActive) cont.resume(s.installedOnDeviceLanguages.any { it.startsWith("en") })
                  }

                  override fun onError(error: Int) {
                    rec.destroy()
                    if (cont.isActive) cont.resume(false)
                  }
                })
          }
        } ?: false
      }

  /** Alternativas de la transcripción, de la más a la menos probable. */
  suspend fun escuchar(ctx: Context): List<String> {
    if (!disponible(ctx)) throw ReglaException.regla("Este teléfono no tiene reconocimiento de voz en inglés sin conexión")
    if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
      throw ReglaException(ReglaException.PERMISO, "Permite el micrófono para responder por voz")
    }
    return withContext(Dispatchers.Main) {
      withTimeoutOrNull(TIMEOUT_ESCUCHA_MS) { reconocer(ctx) }
          ?: throw ReglaException.regla("No se escuchó una respuesta: intenta de nuevo o cambia de modalidad")
    }
  }

  @RequiresApi(Build.VERSION_CODES.S)
  private suspend fun reconocer(ctx: Context): List<String> = suspendCancellableCoroutine { cont ->
    val rec = SpeechRecognizer.createOnDeviceSpeechRecognizer(ctx)
    var destruido = false
    val destruir = {
      if (!destruido) {
        destruido = true
        rec.destroy()
      }
    }
    cont.invokeOnCancellation { ContextCompat.getMainExecutor(ctx).execute(destruir) }
    rec.setRecognitionListener(
        object : RecognitionListener {
          override fun onResults(results: Bundle) {
            val lista = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
            destruir()
            if (cont.isActive) cont.resume(lista)
          }

          override fun onError(error: Int) {
            destruir()
            if (cont.isActive) cont.resumeWithException(ReglaException.regla(mensaje(error)))
          }

          override fun onReadyForSpeech(params: Bundle?) = Unit

          override fun onBeginningOfSpeech() = Unit

          override fun onRmsChanged(rmsdB: Float) = Unit

          override fun onBufferReceived(buffer: ByteArray?) = Unit

          override fun onEndOfSpeech() = Unit

          override fun onPartialResults(partialResults: Bundle?) = Unit

          override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
    rec.startListening(intent())
  }

  private fun intent() =
      Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
          .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
          .putExtra(RecognizerIntent.EXTRA_LANGUAGE, IDIOMA)
          .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
          .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)

  private fun mensaje(error: Int): String =
      when (error) {
        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No se entendió la respuesta: intenta de nuevo"
        SpeechRecognizer.ERROR_AUDIO -> "No se pudo usar el micrófono"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Permite el micrófono para responder por voz"
        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
            "Falta el paquete de inglés sin conexión: usa escritura o selección"
        else -> "El reconocimiento de voz falló (código $error): usa escritura o selección"
      }
}
