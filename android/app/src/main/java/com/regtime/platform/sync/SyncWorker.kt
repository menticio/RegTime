package com.regtime.platform.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.regtime.AppGraph
import com.regtime.data.sync.NubeException
import java.util.concurrent.TimeUnit

/**
 * Respaldo periódico (Documentation/03 §4.3): con red, cada 12 h y backoff exponencial ante fallos
 * transitorios. Antes de subir cierra los días lógicos terminados (resumen_jornada).
 */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

  companion object {
    private const val NOMBRE = "regtime-sync"

    fun programar(context: Context) {
      WorkManager.getInstance(context)
          .enqueueUniquePeriodicWork(
              NOMBRE,
              ExistingPeriodicWorkPolicy.KEEP,
              PeriodicWorkRequestBuilder<SyncWorker>(12, TimeUnit.HOURS)
                  .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                  .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.MINUTES)
                  .build())
    }
  }

  override suspend fun doWork(): Result {
    val graph = AppGraph.get(applicationContext)
    runCatching { graph.resumenes.cerrarDiasPendientes() }
    if (!graph.sync.configurado || graph.sync.estado().email == null) return Result.success()
    return try {
      graph.sync.sincronizar()
      Result.success()
    } catch (e: NubeException) {
      // Sin sesión, credenciales o esquema remoto desalineado: reintentar no ayuda; el error queda en el estado.
      if (e.reintentable) Result.retry() else Result.success()
    }
  }
}
