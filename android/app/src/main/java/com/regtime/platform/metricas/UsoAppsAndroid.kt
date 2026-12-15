package com.regtime.platform.metricas

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import com.regtime.domain.metricas.EventoUso
import com.regtime.domain.metricas.TiempoUso
import com.regtime.domain.metricas.UsoApps
import com.regtime.platform.permissions.PermissionChecker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Minutos en primer plano desde UsageStatsManager (requiere el acceso a estadísticas de uso). */
class UsoAppsAndroid(private val context: Context) : UsoApps {

  /** El SO conserva los eventos detallados unos días: más atrás el dato sería parcial. */
  private val retencionMs = 6L * 24 * 60 * 60 * 1000

  override suspend fun minutosEnPrimerPlano(paquetes: Set<String>, desdeMs: Long, hastaMs: Long): Int? =
      withContext(Dispatchers.IO) {
        if (!PermissionChecker.estadisticasUso(context)) return@withContext null
        if (hastaMs < System.currentTimeMillis() - retencionMs) return@withContext null
        val usm = context.getSystemService(UsageStatsManager::class.java) ?: return@withContext null
        val eventos = usm.queryEvents(desdeMs, hastaMs) ?: return@withContext null
        val lista = ArrayList<EventoUso>()
        val e = UsageEvents.Event()
        while (eventos.hasNextEvent()) {
          eventos.getNextEvent(e)
          when (e.eventType) {
            UsageEvents.Event.ACTIVITY_RESUMED -> lista += EventoUso(e.packageName, true, e.timeStamp)
            UsageEvents.Event.ACTIVITY_PAUSED -> lista += EventoUso(e.packageName, false, e.timeStamp)
          }
        }
        (TiempoUso.milisegundos(lista, paquetes, desdeMs, hastaMs) / 60_000).toInt()
      }
}
