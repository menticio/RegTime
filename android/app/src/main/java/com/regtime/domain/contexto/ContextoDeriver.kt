package com.regtime.domain.contexto

import com.regtime.core.time.Franja
import com.regtime.data.db.entities.TipoContextoZona
import com.regtime.domain.gatekeeper.Contexto

/** Última salida de una zona conocida: base de TRANSITO. */
data class Salida(val tipo: TipoContextoZona, val enMs: Long)

/** Señales crudas ya resueltas a tipos de zona. */
data class Senales(
    /** Tipo de la zona del SSID conectado; null = sin Wi-Fi, SSID ilegible, desconocido o ambiguo (RN-03). */
    val wifi: TipoContextoZona?,
    /** Tipos de las geocercas en las que está el dispositivo. */
    val geocercas: Set<TipoContextoZona>,
    val ultimaSalida: Salida?,
)

/**
 * Contexto (lugar) a partir de las señales (Documentation/flujo_estado/contexto-geografico-horario.md §1).
 * Puro. El Wi-Fi manda sobre la geocerca; geocercas de tipos distintos a la vez son ambiguas.
 */
object ContextoDeriver {

  const val VENTANA_TRANSITO_MS = 3 * 60 * 60_000L

  private val FRANJAS_TRASLADO = setOf(Franja.MANANA, Franja.JORNADA, Franja.TARDE_NOCHE)

  /** Zona en la que está ahora, o null si en ninguna (o ambiguo). */
  fun zona(s: Senales): TipoContextoZona? = s.wifi ?: s.geocercas.singleOrNull()

  /**
   * @param franjaEn franja horaria de un instante (la de la salida, no la de ahora).
   * @param diaLaboral el perfil del día tiene jornada: un fin de semana fuera de zonas es DESCONOCIDO.
   */
  fun derivar(s: Senales, ahoraMs: Long, diaLaboral: Boolean, franjaEn: (Long) -> Franja): Contexto {
    zona(s)?.let { return if (it == TipoContextoZona.CASA) Contexto.CASA else Contexto.EMPRESA }
    val salida = s.ultimaSalida ?: return Contexto.DESCONOCIDO
    val reciente = ahoraMs - salida.enMs in 0..VENTANA_TRANSITO_MS
    return if (diaLaboral && reciente && franjaEn(salida.enMs) in FRANJAS_TRASLADO) Contexto.TRANSITO
    else Contexto.DESCONOCIDO
  }

  /** SSID tal como lo entrega Android: sin comillas; "<unknown ssid>" o vacío = ilegible. */
  fun normalizarSsid(crudo: String?): String? {
    val s = crudo?.trim()?.removeSurrounding("\"") ?: return null
    return s.takeIf { it.isNotEmpty() && it != "<unknown ssid>" }
  }

  /** Tipo de zona del SSID; si el mismo SSID está en zonas de tipos distintos no se asume ninguna. */
  fun tipoDeSsid(ssid: String?, redes: Map<String, Set<TipoContextoZona>>): TipoContextoZona? =
      ssid?.let { redes[it]?.singleOrNull() }
}
