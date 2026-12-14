package com.regtime.domain.contexto

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Lectura de ubicación del dispositivo. */
data class Lectura(val latitud: Double, val longitud: Double, val precisionM: Float, val simulada: Boolean)

/** Zona requerida por una tarea, con sus redes. */
data class ZonaRequerida(
    val nombre: String,
    val latitud: Double?,
    val longitud: Double?,
    val radioMetros: Int,
    val ssids: Set<String>,
)

enum class ResultadoUbicacion {
  VERIFICADA_WIFI,
  VERIFICADA_GPS,
  FUERA_DE_ZONA,
  /** CU-05 FA-03: ubicación simulada (mock). */
  SIMULADA,
  /** CU-05 FA-02 / RN-06: sin señal, timeout o precisión insuficiente. */
  SIN_SENAL,
}

/** RF-09 / CU-05. Puro: la plataforma entrega el SSID y la lectura, aquí se decide. */
object ValidadorUbicacion {

  /** Con una precisión peor que esto la lectura no permite decidir (fallo técnico, no "fuera"). */
  fun precisionMaxima(radioMetros: Int): Float = maxOf(radioMetros, 100).toFloat()

  fun evaluar(zona: ZonaRequerida, ssidActual: String?, lectura: Lectura?): ResultadoUbicacion {
    if (ssidActual != null && ssidActual in zona.ssids) return ResultadoUbicacion.VERIFICADA_WIFI
    // Zona solo con Wi-Fi: sin su red no hay forma de validar.
    if (zona.latitud == null || zona.longitud == null) return ResultadoUbicacion.FUERA_DE_ZONA
    if (lectura == null) return ResultadoUbicacion.SIN_SENAL
    if (lectura.simulada) return ResultadoUbicacion.SIMULADA
    if (lectura.precisionM > precisionMaxima(zona.radioMetros)) return ResultadoUbicacion.SIN_SENAL
    val d = distanciaMetros(lectura.latitud, lectura.longitud, zona.latitud, zona.longitud)
    return if (d <= zona.radioMetros) ResultadoUbicacion.VERIFICADA_GPS else ResultadoUbicacion.FUERA_DE_ZONA
  }

  /** Haversine. */
  fun distanciaMetros(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6_371_000.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
    return 2 * r * asin(sqrt(a))
  }
}
