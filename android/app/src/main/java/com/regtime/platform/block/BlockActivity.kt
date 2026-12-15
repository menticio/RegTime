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
import android.view.Choreographer
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.window.OnBackInvokedDispatcher
import com.regtime.domain.gatekeeper.ReasonCode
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

    fun intent(
        context: Context,
        blockedPackage: String,
        eventUptimeMs: Long,
        motivos: List<ReasonCode> = emptyList(),
        tareasPendientes: Int = 0,
    ): Intent =
        Intent(context, BlockActivity::class.java)
            .putExtra(EXTRA_PACKAGE, blockedPackage)
            .putExtra(EXTRA_EVENT_UPTIME, eventUptimeMs)
            .putStringArrayListExtra(EXTRA_MOTIVOS, ArrayList(motivos.map { it.name }))
            .putExtra(EXTRA_TAREAS, tareasPendientes)
            .addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
  }

  private lateinit var title: TextView
  private lateinit var detail: TextView
  private lateinit var openButton: Button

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
    }
  }
}
