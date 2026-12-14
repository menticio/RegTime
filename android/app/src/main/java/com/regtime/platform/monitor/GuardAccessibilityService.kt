package com.regtime.platform.monitor

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import com.regtime.platform.block.BlockActivity
import com.regtime.platform.diagnostics.SpikeStore

/**
 * Único detector de app en primer plano (ADR-006).
 *
 * Fase 0 (spike): bloquea los paquetes configurados y registra la latencia y el ciclo de vida
 * del servicio. En la Fase 1 la decisión pasa a AccessPolicy + GatekeeperEngine.
 */
class GuardAccessibilityService : AccessibilityService() {

  private companion object {
    /** Evita relanzar el bloqueo por varias ventanas del mismo paquete en ráfaga. */
    const val DEBOUNCE_MS = 800L
  }

  private val lastBlockAt = HashMap<String, Long>()

  override fun onServiceConnected() {
    super.onServiceConnected()
    SpikeStore.setServiceConnected(this, true)
    SpikeStore.append(this, SpikeStore.TYPE_SERVICE_CONNECTED)
  }

  override fun onAccessibilityEvent(event: AccessibilityEvent?) {
    if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
    val pkg = event.packageName?.toString() ?: return
    if (pkg == packageName) return
    if (pkg !in SpikeStore.blockedPackages(this)) return

    val now = SystemClock.uptimeMillis()
    val last = lastBlockAt[pkg]
    if (last != null && now - last < DEBOUNCE_MS) return
    lastBlockAt[pkg] = now

    // event.eventTime usa la misma base que uptimeMillis: sirve para medir la latencia completa.
    performGlobalAction(GLOBAL_ACTION_HOME)
    startActivity(BlockActivity.intent(this, pkg, event.eventTime))
  }

  override fun onInterrupt() {
    SpikeStore.append(this, SpikeStore.TYPE_SERVICE_INTERRUPTED)
  }

  override fun onUnbind(intent: Intent?): Boolean {
    SpikeStore.setServiceConnected(this, false)
    SpikeStore.append(this, SpikeStore.TYPE_SERVICE_UNBOUND)
    return super.onUnbind(intent)
  }

  override fun onDestroy() {
    SpikeStore.setServiceConnected(this, false)
    SpikeStore.append(this, SpikeStore.TYPE_SERVICE_DESTROYED)
    super.onDestroy()
  }
}
