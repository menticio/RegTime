package com.regtime.platform.diagnostics

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/**
 * Almacén mínimo para el spike de la Fase 0 (sin Room todavía).
 *
 * - Lista de paquetes a bloquear.
 * - Estado de conexión del servicio de accesibilidad.
 * - Log circular de eventos (bloqueos con latencia y ciclo de vida del servicio)
 *   para medir latencia y supervivencia nocturna.
 *
 * Se reemplaza por Room en la Fase 1.
 */
object SpikeStore {
  private const val PREFS = "regtime_spike"
  private const val KEY_BLOCKED = "blocked_packages"
  private const val KEY_CONNECTED = "service_connected"
  private const val KEY_CONNECTED_AT = "service_connected_at"
  private const val KEY_LOG = "log"
  private const val MAX_LOG = 500

  const val TYPE_BLOCK = "BLOCK"
  const val TYPE_SERVICE_CONNECTED = "SERVICE_CONNECTED"
  const val TYPE_SERVICE_UNBOUND = "SERVICE_UNBOUND"
  const val TYPE_SERVICE_DESTROYED = "SERVICE_DESTROYED"
  const val TYPE_SERVICE_INTERRUPTED = "SERVICE_INTERRUPTED"

  data class Entry(val at: Long, val type: String, val packageName: String, val latencyMs: Long)

  private val lock = Any()

  @Volatile private var blockedCache: Set<String>? = null

  private fun prefs(context: Context): SharedPreferences =
      context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

  fun blockedPackages(context: Context): Set<String> =
      blockedCache ?: (prefs(context).getStringSet(KEY_BLOCKED, emptySet())?.toSet() ?: emptySet())
          .also { blockedCache = it }

  fun setBlockedPackages(context: Context, packages: Collection<String>) {
    val set = packages.filter { it.isNotBlank() }.toSet()
    prefs(context).edit().putStringSet(KEY_BLOCKED, set).apply()
    blockedCache = set
  }

  fun setServiceConnected(context: Context, connected: Boolean) {
    val editor = prefs(context).edit().putBoolean(KEY_CONNECTED, connected)
    if (connected) editor.putLong(KEY_CONNECTED_AT, System.currentTimeMillis())
    editor.apply()
  }

  fun isServiceConnected(context: Context): Boolean = prefs(context).getBoolean(KEY_CONNECTED, false)

  fun serviceConnectedAt(context: Context): Long = prefs(context).getLong(KEY_CONNECTED_AT, 0L)

  fun append(context: Context, type: String, packageName: String = "", latencyMs: Long = -1) {
    synchronized(lock) {
      val p = prefs(context)
      val current = JSONArray(p.getString(KEY_LOG, "[]"))
      val next = JSONArray()
      val start = maxOf(0, current.length() - (MAX_LOG - 1))
      for (i in start until current.length()) next.put(current.getJSONObject(i))
      next.put(
          JSONObject()
              .put("at", System.currentTimeMillis())
              .put("type", type)
              .put("packageName", packageName)
              .put("latencyMs", latencyMs))
      p.edit().putString(KEY_LOG, next.toString()).apply()
    }
  }

  /** Entradas más recientes primero. */
  fun read(context: Context, limit: Int): List<Entry> {
    synchronized(lock) {
      val arr = JSONArray(prefs(context).getString(KEY_LOG, "[]"))
      val out = ArrayList<Entry>()
      var i = arr.length() - 1
      while (i >= 0 && out.size < limit) {
        val o = arr.getJSONObject(i)
        out.add(Entry(o.getLong("at"), o.getString("type"), o.optString("packageName"), o.optLong("latencyMs", -1)))
        i--
      }
      return out
    }
  }

  fun clear(context: Context) {
    synchronized(lock) { prefs(context).edit().putString(KEY_LOG, "[]").apply() }
  }
}
