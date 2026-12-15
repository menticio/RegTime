package com.regtime.platform.block

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.text.format.DateFormat
import android.view.Choreographer
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.window.OnBackInvokedDispatcher
import com.regtime.AppGraph
import com.regtime.data.db.entities.AlcanceBloqueo
import com.regtime.domain.gatekeeper.ReasonCode
import com.regtime.domain.strikes.StrikeRegistrado
import java.util.Date
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.regtime.platform.diagnostics.SpikeStore

/**
 * Pantalla de bloqueo nativa (sin cargar el bundle JS) para cumplir < 1 s (RNF-02).
 *
 * Muestra los motivos del Gatekeeper y registra la latencia desde el evento de accesibilidad
 * hasta el primer frame dibujado (métrica de la Fase 0).
 */
class BlockActivity : Activity() {

  companion object {
    private const val EXTRA_PACKAGE = "package"
    private const val EXTRA_EVENT_UPTIME = "event_uptime"
    private const val EXTRA_MOTIVOS = "motivos"
    private const val EXTRA_TAREAS = "tareas_pendientes"
    private const val EXTRA_HASTA = "bloqueado_hasta"
    private const val EXTRA_STRIKE_ID = "strike_id"
    private const val EXTRA_STRIKE_NUMERO = "strike_numero"
    private const val EXTRA_STRIKE_CICLO = "strike_ciclo"
    private const val EXTRA_STRIKE_ALCANCE = "strike_alcance"

    /** CU-09: advertencia (Strike n/3) o bloqueo por strikes, con reporte de falso positivo. */
    fun strike(context: Context, paquete: String, s: StrikeRegistrado): Intent =
        intent(context, paquete, -1L, listOf(ReasonCode.ENFRIAMIENTO), 0, s.hastaMs ?: -1L)
            .putExtra(EXTRA_STRIKE_ID, s.id)
            .putExtra(EXTRA_STRIKE_NUMERO, s.numero)
            .putExtra(EXTRA_STRIKE_CICLO, s.ciclo)
            .putExtra(EXTRA_STRIKE_ALCANCE, s.alcance?.name.orEmpty())

    fun intent(
        context: Context,
        blockedPackage: String,
        eventUptimeMs: Long,
        motivos: List<ReasonCode> = emptyList(),
        tareasPendientes: Int = 0,
        bloqueadoHastaMs: Long = -1L,
    ): Intent =
        Intent(context, BlockActivity::class.java)
            .putExtra(EXTRA_PACKAGE, blockedPackage)
            .putExtra(EXTRA_EVENT_UPTIME, eventUptimeMs)
            .putStringArrayListExtra(EXTRA_MOTIVOS, ArrayList(motivos.map { it.name }))
            .putExtra(EXTRA_TAREAS, tareasPendientes)
            .putExtra(EXTRA_HASTA, bloqueadoHastaMs)
            .addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
  }

  private lateinit var title: TextView
  private lateinit var detail: TextView
  private lateinit var openButton: Button
  private lateinit var reportButton: Button
  private var strikeId: String? = null

  /** Paquete pendiente de reto (regla 12); null si el bloqueo es por otra regla. */
  private var paqueteReto: String? = null

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    setContentView(buildLayout())
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      onBackInvokedDispatcher.registerOnBackInvokedCallback(
          OnBackInvokedDispatcher.PRIORITY_DEFAULT) { goHome() }
    }
    render(intent)
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    render(intent)
  }

  @Deprecated("Solo para API < 33; en 33+ se usa OnBackInvokedDispatcher.")
  override fun onBackPressed() = goHome()

  private fun render(intent: Intent) {
    val pkg = intent.getStringExtra(EXTRA_PACKAGE).orEmpty()
    val eventUptime = intent.getLongExtra(EXTRA_EVENT_UPTIME, -1L)
    val motivos =
        intent.getStringArrayListExtra(EXTRA_MOTIVOS).orEmpty().mapNotNull { name ->
          ReasonCode.entries.firstOrNull { it.name == name }
        }
    val tareas = intent.getIntExtra(EXTRA_TAREAS, 0)
    paqueteReto = pkg.takeIf { motivos == listOf(ReasonCode.RETO_REQUERIDO) }
    title.text = if (paqueteReto != null) "Reto de inglés" else "Bloqueado"
    openButton.text = if (paqueteReto != null) "Resolver reto" else "Abrir RegTime"
    val lineas = motivos.map { "• " + MotivoTexto.de(it) }.toMutableList()
    if (tareas > 0) lineas += "($tareas tarea(s) pendiente(s))"
    val hasta = intent.getLongExtra(EXTRA_HASTA, -1L)
    if (hasta > 0) lineas += "Hasta las " + DateFormat.getTimeFormat(this).format(Date(hasta))
    strikeId = intent.getStringExtra(EXTRA_STRIKE_ID)
    if (strikeId != null) renderStrike(intent, lineas)
    reportButton.visibility = if (strikeId != null) View.VISIBLE else View.GONE
    reportButton.isEnabled = true
    reportButton.text = "Reportar falso positivo"
    val cuerpo = (listOf(pkg) + lineas).joinToString("\n")
    detail.text = cuerpo
    if (eventUptime <= 0) return
    // Dos frame callbacks: el segundo corre cuando el primer frame ya se dibujó.
    Choreographer.getInstance().postFrameCallback {
      Choreographer.getInstance().postFrameCallback {
        val latency = SystemClock.uptimeMillis() - eventUptime
        SpikeStore.append(this, SpikeStore.TYPE_BLOCK, pkg, latency)
        detail.text = "$cuerpo\n\nLatencia: $latency ms"
      }
    }
  }

  private fun renderStrike(intent: Intent, lineas: MutableList<String>) {
    val numero = intent.getIntExtra(EXTRA_STRIKE_NUMERO, 1)
    val ciclo = intent.getIntExtra(EXTRA_STRIKE_CICLO, 1)
    lineas.clear()
    when (intent.getStringExtra(EXTRA_STRIKE_ALCANCE)) {
      AlcanceBloqueo.ENFRIAMIENTO.name -> {
        title.text = "Strike 3/3"
        lineas += "Contenido explícito detectado. Enfriamiento: el ocio y esta app quedan bloqueados."
      }
      AlcanceBloqueo.EXTENDIDO_DIA.name -> {
        title.text = "Bloqueado por hoy"
        lineas += "Nueva detección tras el enfriamiento (ciclo $ciclo): el ocio queda bloqueado hasta el fin del día."
      }
      else -> {
        title.text = "Strike $numero/3"
        lineas += "Contenido explícito detectado. Al tercer strike se bloquea el ocio."
      }
    }
    val hasta = intent.getLongExtra(EXTRA_HASTA, -1L)
    if (hasta > 0) lineas += "Hasta las " + DateFormat.getTimeFormat(this).format(Date(hasta))
  }

  /** FA-02: queda marcado para ajustar el umbral; el strike no se revierte. */
  private fun reportarFalsoPositivo() {
    val id = strikeId ?: return
    reportButton.isEnabled = false
    CoroutineScope(Dispatchers.IO).launch {
      val ok = runCatching { AppGraph.get(this@BlockActivity).strikes.reportarFalsoPositivo(id) }.isSuccess
      runOnUiThread { reportButton.text = if (ok) "Reportado (el strike se mantiene)" else "No se pudo reportar" }
    }
  }

  private fun goHome() {
    startActivity(
        Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_HOME)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    finish()
  }

  private fun openApp() {
    val reto = paqueteReto
    val destino =
        if (reto != null) {
          // CU-08: la pantalla del reto en RN; al acertar, Kotlin crea la concesión.
          Intent(Intent.ACTION_VIEW, Uri.parse("regtime://reto?app=${Uri.encode(reto)}")).setPackage(packageName)
        } else packageManager.getLaunchIntentForPackage(packageName)
    destino?.let { startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    finish()
  }

  private fun buildLayout(): LinearLayout {
    val pad = (24 * resources.displayMetrics.density).toInt()
    title = TextView(this).apply {
      textSize = 28f
      setTypeface(typeface, Typeface.BOLD)
      setTextColor(Color.WHITE)
      gravity = Gravity.CENTER
    }
    detail = TextView(this).apply {
      textSize = 16f
      setTextColor(Color.LTGRAY)
      gravity = Gravity.CENTER
      setPadding(0, pad / 2, 0, pad)
    }
    openButton = Button(this).apply { text = "Abrir RegTime"; setOnClickListener { openApp() } }
    val homeButton = Button(this).apply { text = "Ir al inicio"; setOnClickListener { goHome() } }
    reportButton = Button(this).apply {
      text = "Reportar falso positivo"
      visibility = View.GONE
      setOnClickListener { reportarFalsoPositivo() }
    }
    return LinearLayout(this).apply {
      orientation = LinearLayout.VERTICAL
      gravity = Gravity.CENTER
      setBackgroundColor(Color.rgb(18, 18, 24))
      setPadding(pad, pad, pad, pad)
      layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)
      addView(title, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
      addView(detail, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
      addView(openButton, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
      addView(homeButton, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
      addView(reportButton, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }
  }
}
