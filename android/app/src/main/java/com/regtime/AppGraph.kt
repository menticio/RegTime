package com.regtime

import android.content.Context
import com.regtime.data.db.AppDatabase
import com.regtime.data.repo.DaySnapshotRepository
import com.regtime.data.sync.SyncService
import com.regtime.domain.access.AccessPolicy
import com.regtime.domain.contexto.ContextTracker
import com.regtime.domain.contexto.TareaUbicacionService
import com.regtime.domain.contexto.ZonaService
import com.regtime.domain.dia.DiaService
import com.regtime.domain.focus.FocusSessionManager
import com.regtime.domain.foto.TareaFotoService
import com.regtime.domain.metricas.MetricasService
import com.regtime.domain.metricas.ResumenService
import com.regtime.domain.recordatorio.RecordatorioService
import com.regtime.domain.retos.RetoService
import com.regtime.domain.retos.Semilla
import com.regtime.domain.strikes.StrikeService
import com.regtime.platform.contexto.AndroidSensorUbicacion
import com.regtime.platform.metricas.UsoAppsAndroid
import com.regtime.platform.monitor.HardAllowlist
import com.regtime.platform.recordatorio.RecordatorioNotifier
import com.regtime.platform.retos.VozIngles
import com.regtime.platform.sync.PrefsAlmacenSesion
import com.regtime.platform.sync.SupabaseHttp
import com.regtime.platform.visual.AjustesVisuales
import com.regtime.platform.visual.ClasificadorVisual
import com.regtime.platform.time.AndroidClock

/**
 * Grafo de dependencias mínimo (sin framework de DI): una sola instancia por proceso compartida
 * por el servicio de accesibilidad y el módulo del puente.
 */
class AppGraph private constructor(private val context: Context) {
  val db: AppDatabase = AppDatabase.get(context)
  val clock = AndroidClock(context)
  val listaDura = HardAllowlist(context)
  val contexto = ContextTracker(db)
  val snapshots = DaySnapshotRepository(db, clock, contexto) { listaDura.get() }
  val dia = DiaService(db, snapshots)
  val focus = FocusSessionManager(db, snapshots, clock)
  val recordatorios = RecordatorioService(db, snapshots, dia)
  val sensorUbicacion = AndroidSensorUbicacion(context.applicationContext, contexto)
  val tareasUbicacion = TareaUbicacionService(db, snapshots, sensorUbicacion)
  val zonas = ZonaService(db, snapshots, contexto)
  val tareasFoto = TareaFotoService(db, snapshots)
  val retos =
      RetoService(
          db,
          snapshots,
          semilla = { context.assets.open(Semilla.RUTA).bufferedReader().use { Semilla.parse(it.readText()) } },
          vozDisponible = { VozIngles.disponible(context) },
      )
  val strikes = StrikeService(db, snapshots)
  val clasificadorVisual = ClasificadorVisual(context)
  val ajustesVisuales = AjustesVisuales(context)
  val resumenes = ResumenService(db, snapshots, UsoAppsAndroid(context))
  val metricas = MetricasService(db, snapshots, resumenes)
  val sync =
      SyncService(
          db,
          SupabaseHttp.desdeConfig(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_ANON_KEY, clock::nowWallMs),
          PrefsAlmacenSesion(context),
          clock::nowWallMs,
      )
  val accessPolicy = AccessPolicy(db, snapshots, focus, recordatorios, RecordatorioNotifier(context.applicationContext))

  companion object {
    @Volatile private var instancia: AppGraph? = null

    fun get(context: Context): AppGraph =
        instancia ?: synchronized(this) { instancia ?: AppGraph(context.applicationContext).also { instancia = it } }
  }
}
