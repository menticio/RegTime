package com.regtime.domain.dia

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.regtime.data.db.AppDatabase
import com.regtime.data.db.entities.SyncMeta
import com.regtime.data.repo.DaySnapshotRepository
import com.regtime.testutil.FakeClock
import java.time.LocalDateTime
import java.time.LocalTime
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DiaServicePerfilTest {
  private lateinit var db: AppDatabase
  private val clock = FakeClock(LocalDateTime.of(2026, 12, 14, 10, 0)) // lunes
  private lateinit var repo: DaySnapshotRepository
  private lateinit var dia: DiaService

  @Before
  fun setUp() {
    db =
        Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    repo = DaySnapshotRepository(db, clock) { emptySet() }
    dia = DiaService(db, repo)
  }

  @After fun tearDown() = db.close()

  @Test
  fun `el perfil forzado aplica solo al dia logico actual y se puede quitar`() = runBlocking {
    val general = repo.asegurarPerfilPorDefecto()
    val flexible =
        general.copy(
            id = "flex",
            nombre = "Flexible",
            diasSemana = 0,
            esPredeterminado = false,
            horaDespertar = LocalTime.of(6, 0),
            sync = SyncMeta.new(clock.wall))
    db.perfiles().upsert(flexible)

    dia.forzarPerfilHoy("flex", "Día libre")
    assertEquals("Flexible", dia.estadoDia().perfilNombre)
    assertEquals("flex", dia.perfilForzadoHoy())

    clock.avanzarMin(24 * 60)
    assertEquals("General", dia.estadoDia().perfilNombre)
    clock.avanzarMin(-24 * 60)

    dia.forzarPerfilHoy(null, null)
    assertNull(dia.perfilForzadoHoy())
    assertEquals("General", dia.estadoDia().perfilNombre)

    dia.forzarPerfilHoy("flex", null) // se puede volver a forzar tras quitarlo
    assertEquals("Flexible", dia.estadoDia().perfilNombre)
  }
}
