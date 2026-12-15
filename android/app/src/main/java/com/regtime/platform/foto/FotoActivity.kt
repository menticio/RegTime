package com.regtime.platform.foto

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import com.regtime.domain.foto.EvaluadorLuz
import com.regtime.domain.foto.MedicionLuz
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Foto en vivo para RF-07 (CameraX, nunca desde la galería). Al pulsar «Tomar foto» se promedia la
 * luma de los siguientes fotogramas del análisis y se devuelve solo ese número: la imagen no se
 * guarda, no se registra y no sale de memoria (RNF-03).
 */
class FotoActivity : ComponentActivity() {

  companion object {
    private const val EXTRA_SOLICITUD = "solicitud"

    fun intent(context: Context, solicitudId: String): Intent =
        Intent(context, FotoActivity::class.java).putExtra(EXTRA_SOLICITUD, solicitudId)
  }

  private lateinit var solicitudId: String
  private var entregado = false
  private val analisis: ExecutorService = Executors.newSingleThreadExecutor()

  /** Solo se toca en el hilo de análisis. */
  private var restantes = 0
  private val lecturas = ArrayList<Double>()

  private lateinit var vista: PreviewView
  private lateinit var estado: TextView
  private lateinit var tomar: Button

  private val permiso =
      registerForActivityResult(ActivityResultContracts.RequestPermission()) { concedido ->
        if (concedido) iniciarCamara() else entregar(FotoSolicitudes.Resultado.SinPermiso)
      }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    solicitudId = intent.getStringExtra(EXTRA_SOLICITUD) ?: return finish()
    setContentView(construirVista())
    if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
      iniciarCamara()
    } else {
      permiso.launch(Manifest.permission.CAMERA)
    }
  }

  override fun onDestroy() {
    // Atrás o cierre sin foto = cancelada (configChanges evita recrear la actividad al girar).
    if (isFinishing && !entregado) {
      entregado = true
      FotoSolicitudes.completar(solicitudId, FotoSolicitudes.Resultado.Cancelada)
    }
    analisis.shutdown()
    super.onDestroy()
  }

  private fun iniciarCamara() {
    val futuro = ProcessCameraProvider.getInstance(this)
    futuro.addListener(
        {
          try {
            val proveedor = futuro.get()
            val preview = Preview.Builder().build().also { it.surfaceProvider = vista.surfaceProvider }
            val analizador =
                ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build().also {
                  it.setAnalyzer(analisis, ::analizar)
                }
            val selector =
                if (runCatching { proveedor.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) }.getOrDefault(false)) {
                  CameraSelector.DEFAULT_BACK_CAMERA
                } else CameraSelector.DEFAULT_FRONT_CAMERA
            proveedor.unbindAll()
            proveedor.bindToLifecycle(this, selector, preview, analizador)
            tomar.isEnabled = true
          } catch (e: Exception) {
            entregar(FotoSolicitudes.Resultado.Fallo("No se pudo abrir la cámara: ${e.message ?: e.javaClass.simpleName}"))
          }
        },
        ContextCompat.getMainExecutor(this))
  }

  private fun tomarFoto() {
    tomar.isEnabled = false
    estado.text = "Midiendo la luz…"
    analisis.execute {
      lecturas.clear()
      restantes = EvaluadorLuz.FOTOGRAMAS
    }
  }

  private fun analizar(imagen: ImageProxy) {
    imagen.use {
      if (restantes <= 0) return
      val plano = it.planes[0]
      val buffer = plano.buffer
      val bytes = ByteArray(buffer.remaining())
      buffer.get(bytes)
      lecturas += EvaluadorLuz.mediaY(bytes, it.width, it.height, plano.rowStride, plano.pixelStride)
      restantes--
      if (restantes == 0) {
        val medicion = MedicionLuz(lecturas.average(), lecturas.size)
        lecturas.clear()
        runOnUiThread { entregar(FotoSolicitudes.Resultado.Medida(medicion)) }
      }
    }
  }

  private fun entregar(resultado: FotoSolicitudes.Resultado) {
    if (entregado) return
    entregado = true
    FotoSolicitudes.completar(solicitudId, resultado)
    finish()
  }

  private fun construirVista(): FrameLayout {
    val pad = (16 * resources.displayMetrics.density).toInt()
    vista = PreviewView(this)
    estado =
        TextView(this).apply {
          text = "Encuadra lo que quieres validar con buena luz"
          setTextColor(Color.WHITE)
          gravity = Gravity.CENTER
          setPadding(0, 0, 0, pad / 2)
        }
    tomar = Button(this).apply {
      text = "Tomar foto"
      isEnabled = false
      setOnClickListener { tomarFoto() }
    }
    val cancelar = Button(this).apply {
      text = "Cancelar"
      setOnClickListener { finish() }
    }
    val controles =
        LinearLayout(this).apply {
          orientation = LinearLayout.VERTICAL
          setBackgroundColor(Color.argb(170, 0, 0, 0))
          setPadding(pad, pad, pad, pad)
          addView(estado, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
          addView(tomar, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
          addView(cancelar, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
    return FrameLayout(this).apply {
      setBackgroundColor(Color.BLACK)
      addView(vista, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
      addView(controles, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM))
    }
  }
}
