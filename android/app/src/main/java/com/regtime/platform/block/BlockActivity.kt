package com.regtime.platform.block

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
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
import com.regtime.platform.diagnostics.SpikeStore

/**
 * Pantalla de bloqueo nativa (sin cargar el bundle JS) para cumplir < 1 s (RNF-02).
 *
 * Fase 0: muestra el paquete bloqueado y la latencia medida desde el evento de accesibilidad
 * hasta el primer frame dibujado. En la Fase 1 mostrará los motivos del Gatekeeper.
 */
class BlockActivity : Activity() {

  companion object {
    private const val EXTRA_PACKAGE = "package"
    private const val EXTRA_EVENT_UPTIME = "event_uptime"

    fun intent(context: Context, blockedPackage: String, eventUptimeMs: Long): Intent =
        Intent(context, BlockActivity::class.java)
            .putExtra(EXTRA_PACKAGE, blockedPackage)
            .putExtra(EXTRA_EVENT_UPTIME, eventUptimeMs)
            .addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
  }

  private lateinit var title: TextView
  private lateinit var detail: TextView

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
    title.text = "Bloqueado"
    detail.text = pkg
    if (eventUptime <= 0) return
    // Dos frame callbacks: el segundo corre cuando el primer frame ya se dibujó.
    Choreographer.getInstance().postFrameCallback {
      Choreographer.getInstance().postFrameCallback {
        val latency = SystemClock.uptimeMillis() - eventUptime
        SpikeStore.append(this, SpikeStore.TYPE_BLOCK, pkg, latency)
        detail.text = "$pkg\nLatencia: $latency ms"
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
    packageManager.getLaunchIntentForPackage(packageName)?.let {
      startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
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
    val openButton = Button(this).apply { text = "Abrir RegTime"; setOnClickListener { openApp() } }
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
