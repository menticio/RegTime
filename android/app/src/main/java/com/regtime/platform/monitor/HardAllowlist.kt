package com.regtime.platform.monitor

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.provider.Telephony
import android.telecom.TelecomManager
import android.view.inputmethod.InputMethodManager

/**
 * Paquetes que nunca se bloquean (fila 0 de la precedencia): la propia app, launchers, teclados,
 * marcador y SMS predeterminados, ajustes y System UI. Se recalcula como mucho cada minuto.
 */
class HardAllowlist(private val context: Context) {
  private companion object {
    const val TTL_MS = 60_000L
    val FIJOS = setOf("com.android.settings", "com.android.systemui", "com.android.emergency", "android")
  }

  @Volatile private var cache: Set<String> = emptySet()
  @Volatile private var calculadoEn = Long.MIN_VALUE

  fun get(): Set<String> {
    val now = SystemClock.elapsedRealtime()
    if (now - calculadoEn < TTL_MS && cache.isNotEmpty()) return cache
    return calcular().also {
      cache = it
      calculadoEn = now
    }
  }

  private fun calcular(): Set<String> {
    val pm = context.packageManager
    val out = HashSet(FIJOS)
    out += context.packageName
    pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
        .forEach { out += it.activityInfo.packageName }
    (context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
        .enabledInputMethodList
        .forEach { out += it.packageName }
    (context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager)?.defaultDialerPackage?.let { out += it }
    Telephony.Sms.getDefaultSmsPackage(context)?.let { out += it }
    return out
  }
}
