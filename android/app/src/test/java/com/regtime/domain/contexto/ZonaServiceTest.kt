package com.regtime.domain.contexto

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.regtime.data.db.AppDatabase
import com.regtime.data.db.entities.TipoContextoZona
import com.regtime.data.repo.DaySnapshotRepository
import com.regtime.domain.dia.ReglaException
import com.regtime.domain.gatekeeper.Contexto
import com.regtime.testutil.FakeClock
import java.time.LocalDateTime
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ZonaServiceTest {
  private lateinit var db: AppDatabase
  private val clock = FakeClock(LocalDateTime.of(2026, 12, 14, 10, 0))
  private lateinit var tracker: ContextTracker
  private lateinit var repo: DaySnapshotRepository
  private lateinit var zonas: ZonaService

  @Before
  fun setUp() {
    db =
        Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    tracker = ContextTracker(db)
    repo = DaySnapshotRepository(db, clock, tracker) { emptySet() }
    zonas = ZonaService(db, repo, tracker)
  }

  @After fun tearDown() = db.close()

  private fun zona(
      lat: Double? = null,
      lon: Double? = null,
      radio: Int = 150,
      ssids: List<String> = listOf("\"Casa5G\"", "Casa5G"),
  ) = ZonaNueva(null, "Casa", TipoContextoZona.CASA, lat, lon, radio, ssids)

  @Test
  fun `guarda redes normalizadas y el contexto las usa de inmediato`() = runBlocking {
    tracker.alCambiarWifi("Casa5G", clock.wall)
    assertEquals(Contexto.DESCONOCIDO, repo.snapshot().contexto)

    val z = zonas.guardar(zona())
    assertEquals(listOf("Casa5G"), z.ssids)
    assertEquals(Contexto.CASA, repo.snapshot().contexto)

    zonas.eliminar(z.zona.id)
    assertTrue(zonas.zonas().isEmpty())
    assertEquals(Contexto.DESCONOCIDO, repo.snapshot().contexto)
  }

  @Test
  fun `validaciones de zona`() {
    fun falla(z: ZonaNueva) = assertThrows(ReglaException::class.java) { runBlocking { zonas.guardar(z) } }
    falla(zona(ssids = emptyList()))
    falla(zona(lat = 4.6))
    falla(zona(lat = 95.0, lon = 0.0))
    falla(zona(lat = 4.6, lon = -74.0, radio = 50))
    falla(zona().copy(nombre = " "))
  }
}
