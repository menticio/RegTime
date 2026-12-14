package com.regtime.domain.contexto

import com.regtime.core.id.Uuid7
import com.regtime.core.time.Franja
import com.regtime.core.time.TimePoint
import com.regtime.data.db.AppDatabase
import com.regtime.data.db.entities.EventoAuditoriaEntity
import com.regtime.data.db.entities.SyncMeta
import com.regtime.data.db.entities.TipoContextoZona
import com.regtime.data.db.entities.TipoEvento
import com.regtime.domain.gatekeeper.Contexto
import java.time.LocalDate
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

/** Contexto vigente y la señal que lo determinó, para la UI. */
data class ContextoActual(val contexto: Contexto, val fuente: String, val ssid: String?)

/**
 * Dueño del contexto (lugar). Las señales (Wi-Fi y geocercas) llegan de la plataforma; el contexto
 * se deriva al leer (TRANSITO caduca con el tiempo). No hay tabla: el último evento CONTEXTO de
 * eventos_auditoria guarda las señales y permite restaurarlas tras la muerte del proceso
 * (Documentation/05-modelo-de-datos.md §2).
 */
class ContextTracker(private val db: AppDatabase) {
  private val mutex = Mutex()
  private var restaurado = false

  private var ssid: String? = null
  private val geocercas = HashSet<String>()
  private var salida: Salida? = null
  private var ultimoAuditado: Contexto? = null

  private var zonasPorId: Map<String, TipoContextoZona>? = null
  private var redes: Map<String, Set<TipoContextoZona>>? = null

  /** Las zonas cambiaron: se recargan al leer. */
  suspend fun invalidarZonas() = mutex.withLock {
    zonasPorId = null
    redes = null
  }

  suspend fun alCambiarWifi(ssidCrudo: String?, ahoraMs: Long) =
      mutex.withLock {
        restaurar()
        conSalida(ahoraMs) { ssid = ContextoDeriver.normalizarSsid(ssidCrudo) }
      }

  suspend fun alCambiarGeocerca(zonaId: String, dentro: Boolean, ahoraMs: Long) =
      mutex.withLock {
        restaurar()
        conSalida(ahoraMs) { if (dentro) geocercas += zonaId else geocercas -= zonaId }
      }

  /**
   * Contexto en [ahora]. Registra la transición en auditoría (RNF-08) si cambió desde la última vez.
   */
  suspend fun contexto(ahora: TimePoint, fecha: LocalDate, diaLaboral: Boolean, franjaEn: suspend (Long) -> Franja): Contexto =
      mutex.withLock {
        restaurar()
        val s = senales()
        val franjaSalida = s.ultimaSalida?.let { franjaEn(it.enMs) }
        val contexto = ContextoDeriver.derivar(s, ahora.wallMs, diaLaboral) { franjaSalida ?: Franja.DESCANSO }
        if (contexto != ultimoAuditado) {
          auditar(ahora, fecha, ultimoAuditado, contexto)
          ultimoAuditado = contexto
        }
        contexto
      }

  /** Para la UI: qué señal manda ahora. */
  suspend fun fuente(): Pair<String, String?> =
      mutex.withLock {
        restaurar()
        val s = senales()
        val f = when {
          s.wifi != null -> "WIFI"
          s.geocercas.isNotEmpty() -> "GEOCERCA"
          else -> "NINGUNA"
        }
        f to ssid
      }

  /** Tipo de zona del SSID conectado ahora (validación de tareas UBICACION por Wi-Fi). */
  suspend fun ssidActual(): String? = mutex.withLock { restaurar(); ssid }

  // ---------- Internos ----------

  /** Aplica un cambio de señal y, si con él se sale de una zona conocida, anota la salida. */
  private suspend fun conSalida(ahoraMs: Long, cambio: () -> Unit) {
    val antes = ContextoDeriver.zona(senales())
    cambio()
    val despues = ContextoDeriver.zona(senales())
    if (antes != null && despues == null) salida = Salida(antes, ahoraMs)
    if (despues != null) salida = null
  }

  private suspend fun senales(): Senales {
    val zonas = zonasPorId ?: db.zonas().activas().associate { it.id to it.tipoContexto }.also { zonasPorId = it }
    val porSsid =
        redes
            ?: db.zonas()
                .redes()
                .mapNotNull { r -> zonas[r.zonaId]?.let { r.ssid to it } }
                .groupBy({ it.first }, { it.second })
                .mapValues { it.value.toSet() }
                .also { redes = it }
    return Senales(
        wifi = ContextoDeriver.tipoDeSsid(ssid, porSsid),
        geocercas = geocercas.mapNotNull { zonas[it] }.toSet(),
        ultimaSalida = salida,
    )
  }

  private suspend fun restaurar() {
    if (restaurado) return
    restaurado = true
    val ultimo = db.auditoria().ultimo(TipoEvento.CONTEXTO) ?: return
    ultimoAuditado = ultimo.aEstado?.let { runCatching { Contexto.valueOf(it) }.getOrNull() }
    val p = ultimo.payloadJson?.let(::JSONObject) ?: return
    ssid = p.optString("ssid").takeIf { it.isNotEmpty() }
    p.optJSONArray("geocercas")?.let { a -> (0 until a.length()).forEach { geocercas += a.getString(it) } }
    val tipo = p.optString("salidaTipo").takeIf { it.isNotEmpty() }
    if (tipo != null) salida = Salida(TipoContextoZona.valueOf(tipo), p.getLong("salidaEn"))
  }

  private suspend fun auditar(ahora: TimePoint, fecha: LocalDate, de: Contexto?, a: Contexto) {
    val payload =
        JSONObject()
            .put("ssid", ssid ?: "")
            .put("geocercas", JSONArray(geocercas.toList()))
            .apply { salida?.let { put("salidaTipo", it.tipo.name).put("salidaEn", it.enMs) } }
    db.auditoria()
        .insertar(
            EventoAuditoriaEntity(
                id = Uuid7.generate(ahora.wallMs),
                ocurridoEn = ahora.wallMs,
                fechaLogica = fecha,
                tipo = TipoEvento.CONTEXTO,
                entidad = "contexto",
                deEstado = de?.name,
                aEstado = a.name,
                payloadJson = payload.toString(),
                sync = SyncMeta.new(ahora.wallMs),
            ))
  }
}
