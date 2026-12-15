package com.regtime.domain.retos

import org.json.JSONArray

/** Banco semilla en assets: `[{"t": término, "s": significado, "e": ejemplo}]`. */
object Semilla {
  const val RUTA = "retos/semilla.json"

  fun parse(json: String): List<TerminoSemilla> {
    val arreglo = JSONArray(json)
    return (0 until arreglo.length()).map {
      val o = arreglo.getJSONObject(it)
      TerminoSemilla(o.getString("t"), o.getString("s"), o.optString("e").takeIf(String::isNotBlank))
    }
  }
}
