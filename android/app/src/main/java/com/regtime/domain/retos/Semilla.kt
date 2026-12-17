package com.regtime.domain.retos

import org.json.JSONArray

/**
 * Banco semilla en assets: `[{"t": término, "s": significado, "e": ejemplo, "n": nivel}]`.
 * `n` es opcional (nivel MCER); sin él el término es B1.
 */
object Semilla {
  const val RUTA = "retos/semilla.json"
  const val NIVEL_POR_DEFECTO = "B1"

  fun parse(json: String): List<TerminoSemilla> {
    val arreglo = JSONArray(json)
    return (0 until arreglo.length()).map {
      val o = arreglo.getJSONObject(it)
      TerminoSemilla(
          o.getString("t"),
          o.getString("s"),
          o.optString("e").takeIf(String::isNotBlank),
          o.optString("n").takeIf(String::isNotBlank) ?: NIVEL_POR_DEFECTO,
      )
    }
  }
}
