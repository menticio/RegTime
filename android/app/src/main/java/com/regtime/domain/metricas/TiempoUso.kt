package com.regtime.domain.metricas

/** Evento de primer plano del SO (UsageEvents): una app pasa a primer plano o lo deja. */
data class EventoUso(val paquete: String, val enPrimerPlano: Boolean, val instanteMs: Long)

/** Puerto de plataforma: minutos en primer plano de [paquetes]; null sin permiso de estadísticas de uso. */
fun interface UsoApps {
  suspend fun minutosEnPrimerPlano(paquetes: Set<String>, desdeMs: Long, hastaMs: Long): Int?
}

/** Suma el tiempo en primer plano a partir de los eventos del SO. Función pura. */
object TiempoUso {
  fun milisegundos(eventos: List<EventoUso>, paquetes: Set<String>, desdeMs: Long, hastaMs: Long): Long {
    if (hastaMs <= desdeMs) return 0
    val abiertos = HashMap<String, Long>()
    var total = 0L
    for (e in eventos.sortedBy { it.instanteMs }) {
      if (e.paquete !in paquetes) continue
      val t = e.instanteMs.coerceIn(desdeMs, hastaMs)
      if (e.enPrimerPlano) {
        abiertos.putIfAbsent(e.paquete, t)
      } else {
        // Un cierre sin apertura previa significa que la app ya estaba abierta al inicio del rango.
        val inicio = abiertos.remove(e.paquete) ?: desdeMs
        total += t - inicio
      }
    }
    abiertos.values.forEach { total += hastaMs - it }
    return total
  }
}
