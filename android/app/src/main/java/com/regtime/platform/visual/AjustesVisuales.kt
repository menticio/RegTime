package com.regtime.platform.visual

import android.content.Context
import com.regtime.domain.visual.EscaneoVisual

/**
 * Umbral del modelo y métricas del escáner (CU-09 FA-03, presupuesto térmico, ms por inferencia).
 * Solo contadores: ninguna captura ni puntuación por frame se guarda (RNF-03).
 */
class AjustesVisuales(context: Context) {
  private val prefs = context.applicationContext.getSharedPreferences("regtime_visual", Context.MODE_PRIVATE)

  data class Estadisticas(
      val capturas: Long,
      val fallidas: Long,
      val sinCambio: Long,
      val inferencias: Long,
      val msInferenciaPromedio: Long,
      val enAhorro: Long,
  )

  var umbral: Float
    get() = prefs.getFloat("umbral", EscaneoVisual.UMBRAL_DEFECTO)
    set(valor) = prefs.edit().putFloat("umbral", valor.coerceIn(0.5f, 0.99f)).apply()

  @Synchronized
  fun contar(captura: Boolean = false, fallida: Boolean = false, sinCambio: Boolean = false, msInferencia: Long? = null, ahorro: Boolean = false) {
    prefs.edit().apply {
      if (captura) putLong("capturas", prefs.getLong("capturas", 0) + 1)
      if (fallida) putLong("fallidas", prefs.getLong("fallidas", 0) + 1)
      if (sinCambio) putLong("sin_cambio", prefs.getLong("sin_cambio", 0) + 1)
      if (ahorro) putLong("ahorro", prefs.getLong("ahorro", 0) + 1)
      if (msInferencia != null) {
        putLong("inferencias", prefs.getLong("inferencias", 0) + 1)
        putLong("ms_total", prefs.getLong("ms_total", 0) + msInferencia)
      }
    }.apply()
  }

  fun estadisticas(): Estadisticas {
    val inferencias = prefs.getLong("inferencias", 0)
    return Estadisticas(
        capturas = prefs.getLong("capturas", 0),
        fallidas = prefs.getLong("fallidas", 0),
        sinCambio = prefs.getLong("sin_cambio", 0),
        inferencias = inferencias,
        msInferenciaPromedio = if (inferencias == 0L) 0 else prefs.getLong("ms_total", 0) / inferencias,
        enAhorro = prefs.getLong("ahorro", 0),
    )
  }

  fun reiniciarEstadisticas() {
    prefs.edit().apply { listOf("capturas", "fallidas", "sin_cambio", "ahorro", "inferencias", "ms_total").forEach(::remove) }.apply()
  }
}
