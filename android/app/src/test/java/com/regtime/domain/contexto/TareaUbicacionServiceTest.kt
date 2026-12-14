package com.regtime.domain.contexto

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.regtime.data.db.AppDatabase
import com.regtime.data.db.entities.CategoriaTarea
import com.regtime.data.db.entities.SyncMeta
import com.regtime.data.db.entities.TipoContextoZona
import com.regtime.data.db.entities.TipoEvento
import com.regtime.data.db.entities.TipoValidacion
import com.regtime.data.db.entities.ZonaEntity
import com.regtime.data.db.entities.ZonaWifiEntity
import com.regtime.data.repo.DaySnapshotRepository
import com.regtime.domain.dia.DiaService
import com.regtime.domain.dia.ReglaException
import com.regtime.domain.dia.TareaNueva
import com.regtime.domain.gatekeeper.EstadoTarea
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
class TareaUbicacionServiceTest {
  private lateinit var db: AppDatabase
  private val clock = FakeClock(LocalDateTime.of(2026, 12, 14, 9, 0))
  private lateinit var repo: DaySnapshotRepository
  private lateinit var dia: DiaService
  private val sensor =
      object : SensorUbicacion {
        var ssid: String? = null
        var lectura: Lectura? = null

        override suspend fun ssid() = ssid

        override suspend fun lectura(timeoutMs: Long) = lectura
      }
  private lateinit var servicio: TareaUbicacionService
  private lateinit var tareaId: String

  @Before
  fun setUp(): Unit = runBlocking {
    db =
        Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    repo = DaySnapshotRepository(db, clock) { emptySet() }
    dia = DiaService(db, repo)
    servicio = TareaUbicacionService(db, repo, sensor)
    db.zonas().upsert(ZonaEntity("ofi", "Oficina", TipoContextoZona.EMPRESA, 4.598056, -74.076111, 150, SyncMeta.new(clock.wall)))
    db.zonas().insertarRedes(listOf(ZonaWifiEntity("ofi", "Corp")))
    tareaId =
        dia.agregarTareaAdHoc(
                TareaNueva("Llegar a la oficina", CategoriaTarea.EMPRESA, TipoValidacion.UBICACION, true, zonaRequeridaId = "ofi"))
            .id
  }

  @After fun tearDown() = db.close()

  @Test
  fun `verifica por wifi de la zona`() = runBlocking {
    sensor.ssid = "Corp"
    assertEquals(ResultadoTareaUbicacion.VERIFICADA, servicio.completar(tareaId, null))
    assertEquals(EstadoTarea.VERIFICADA, db.tareas().porId(tareaId)!!.estado)
  }

  @Test
  fun `fuera de zona se rechaza y mock se audita como manipulacion`() = runBlocking {
    sensor.lectura = Lectura(4.61, -74.07, 15f, simulada = false)
    assertThrows(ReglaException::class.java) { runBlocking { servicio.completar(tareaId, null) } }

    sensor.lectura = Lectura(4.598056, -74.076111, 5f, simulada = true)
    assertThrows(ReglaException::class.java) { runBlocking { servicio.completar(tareaId, null) } }
    assertTrue(db.auditoria().hayEvento(repo.resolverDia().fecha, TipoEvento.MANIPULACION))
    assertEquals(EstadoTarea.PENDIENTE, db.tareas().porId(tareaId)!!.estado)
  }

  @Test
  fun `la alternativa tecnica solo vale tras un fallo de senal`() = runBlocking {
    assertThrows(ReglaException::class.java) { runBlocking { servicio.completar(tareaId, "Foto del edificio") } }

    sensor.lectura = null
    assertEquals(ResultadoTareaUbicacion.SIN_SENAL, servicio.completar(tareaId, null))
    assertEquals(ResultadoTareaUbicacion.PENDIENTE_VALIDACION_TECNICA, servicio.completar(tareaId, "Confirmé con el jefe"))
    assertEquals(EstadoTarea.PENDIENTE_VALIDACION_TECNICA, db.tareas().porId(tareaId)!!.estado)
  }

  @Test
  fun `una tarea UBICACION exige una zona existente`() {
    assertThrows(ReglaException::class.java) {
      runBlocking { dia.agregarTareaAdHoc(TareaNueva("X", CategoriaTarea.HABITO, TipoValidacion.UBICACION, false, zonaRequeridaId = "nope")) }
    }
  }
}
