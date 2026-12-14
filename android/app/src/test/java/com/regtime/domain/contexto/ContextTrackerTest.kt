package com.regtime.domain.contexto

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.regtime.data.db.AppDatabase
import com.regtime.data.db.entities.SyncMeta
import com.regtime.data.db.entities.TipoContextoZona
import com.regtime.data.db.entities.TipoEvento
import com.regtime.data.db.entities.ZonaEntity
import com.regtime.data.db.entities.ZonaWifiEntity
import com.regtime.data.repo.DaySnapshotRepository
import com.regtime.domain.gatekeeper.Contexto
import com.regtime.testutil.FakeClock
import java.time.LocalDateTime
import java.time.LocalTime
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ContextTrackerTest {
  private lateinit var db: AppDatabase
  private val clock = FakeClock(LocalDateTime.of(2026, 12, 14, 7, 0)) // lunes, MANANA
  private lateinit var tracker: ContextTracker
  private lateinit var repo: DaySnapshotRepository

  @Before
  fun setUp(): Unit = runBlocking {
    db =
        Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    tracker = ContextTracker(db)
    repo = DaySnapshotRepository(db, clock, tracker) { emptySet() }
    val perfil = repo.asegurarPerfilPorDefecto()
    db.perfiles().upsert(perfil.copy(jornadaInicio = LocalTime.of(8, 0), jornadaFin = LocalTime.of(17, 0)))
    for ((id, tipo, ssid) in listOf(Triple("casa", TipoContextoZona.CASA, "Casa5G"), Triple("ofi", TipoContextoZona.EMPRESA, "Corp"))) {
      db.zonas().upsert(ZonaEntity(id, id, tipo, sync = SyncMeta.new(clock.wall)))
      db.zonas().insertarRedes(listOf(ZonaWifiEntity(id, ssid)))
    }
  }

  @After fun tearDown() = db.close()

  private suspend fun contexto() = repo.snapshot().contexto

  @Test
  fun `casa, transito al salir y empresa al llegar, con auditoria de cada cambio`() = runBlocking {
    tracker.alCambiarWifi("\"Casa5G\"", clock.wall)
    assertEquals(Contexto.CASA, contexto())

    clock.avanzarMin(5)
    tracker.alCambiarWifi(null, clock.wall)
    assertEquals(Contexto.TRANSITO, contexto())

    clock.avanzarMin(60)
    tracker.alCambiarWifi("Corp", clock.wall)
    assertEquals(Contexto.EMPRESA, contexto())
    assertEquals(Contexto.EMPRESA, contexto()) // sin cambio: no se audita de nuevo

    val eventos = db.auditoria().delDia(repo.resolverDia().fecha, 20).filter { it.tipo == TipoEvento.CONTEXTO }
    assertEquals(listOf("EMPRESA", "TRANSITO", "CASA"), eventos.map { it.aEstado })
  }

  @Test
  fun `el transito caduca a las 3 horas`() = runBlocking {
    tracker.alCambiarWifi("Casa5G", clock.wall)
    contexto()
    tracker.alCambiarWifi(null, clock.wall)
    clock.avanzarMin(3 * 60 + 1)
    assertEquals(Contexto.DESCONOCIDO, contexto())
  }

  @Test
  fun `la salida sobrevive a la muerte del proceso`() = runBlocking {
    tracker.alCambiarWifi("Casa5G", clock.wall)
    contexto()
    clock.avanzarMin(1)
    tracker.alCambiarWifi(null, clock.wall)
    assertEquals(Contexto.TRANSITO, contexto())

    val nuevo = ContextTracker(db)
    val repo2 = DaySnapshotRepository(db, clock, nuevo) { emptySet() }
    clock.avanzarMin(30)
    assertEquals(Contexto.TRANSITO, repo2.snapshot().contexto)
  }

  @Test
  fun `geocerca sin wifi y zonas nuevas tras invalidar`() = runBlocking {
    tracker.alCambiarGeocerca("ofi", dentro = true, clock.wall)
    assertEquals(Contexto.EMPRESA, contexto())

    db.zonas().insertarRedes(listOf(ZonaWifiEntity("casa", "Casa2")))
    tracker.invalidarZonas()
    tracker.alCambiarWifi("Casa2", clock.wall)
    assertEquals(Contexto.CASA, contexto())
  }
}
