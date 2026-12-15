package com.regtime.domain.metricas

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.regtime.data.db.AppDatabase
import com.regtime.data.db.entities.AppClasificadaEntity
import com.regtime.data.db.entities.CategoriaTarea
import com.regtime.data.db.entities.EstadoSesion
import com.regtime.data.db.entities.IntentoRetoEntity
import com.regtime.data.db.entities.ModalidadReto
import com.regtime.data.db.entities.RetoInglesEntity
import com.regtime.data.db.entities.RigorFocus
import com.regtime.data.db.entities.SesionFocoEntity
import com.regtime.data.db.entities.SyncMeta
import com.regtime.data.db.entities.TipoEvento
import com.regtime.data.db.entities.TipoValidacion
import com.regtime.data.db.entities.TipoValidacionPaso
import com.regtime.data.repo.DaySnapshotRepository
import com.regtime.domain.dia.DiaService
import com.regtime.domain.dia.PasoNuevo
import com.regtime.domain.dia.TareaNueva
import com.regtime.domain.gatekeeper.CategoriaApp
import com.regtime.testutil.FakeClock
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ResumenServiceTest {
  private lateinit var db: AppDatabase
  private val clock = FakeClock(LocalDateTime.of(2026, 12, 14, 10, 0))
  private lateinit var repo: DaySnapshotRepository
  private lateinit var dia: DiaService
  private var minutosUso: Int? = 42
  private var rangoUso: Pair<Long, Long>? = null
  private lateinit var resumen: ResumenService
  private lateinit var metricas: MetricasService
  private val lunes = LocalDate.of(2026, 12, 14)

  @Before
  fun setUp(): Unit = runBlocking {
    db =
        Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    repo = DaySnapshotRepository(db, clock) { emptySet() }
    dia = DiaService(db, repo)
    resumen =
        ResumenService(db, repo) { paquetes, desde, hasta ->
          assertEquals(setOf("com.juego"), paquetes)
          rangoUso = desde to hasta
          minutosUso
        }
    metricas = MetricasService(db, repo, resumen)
    db.apps().upsertAll(listOf(AppClasificadaEntity("com.juego", "Juego", CategoriaApp.ENTRETENIMIENTO, sync = SyncMeta.new(clock.wall))))

    // Actividad del lunes: rutina de un paso hecha, 2 tareas (1 verificada), 25 min de foco, 1 reto, 1 manipulación.
    dia.guardarPasosRutina(listOf(PasoNuevo(null, "Agua", TipoValidacionPaso.CONFIRMACION, null)))
    dia.completarPaso(dia.pasosDeHoy().single().paso.id, null)
    val hecha = dia.agregarTareaAdHoc(TareaNueva("Informe", CategoriaTarea.EMPRESA, TipoValidacion.CONFIRMACION, true))
    dia.agregarTareaAdHoc(TareaNueva("Llamar", CategoriaTarea.EMPRESA, TipoValidacion.CONFIRMACION, false))
    dia.confirmarTarea(hecha.id, null)
    db.focus()
        .upsertSesion(
            SesionFocoEntity(
                "s1", hecha.id, lunes, EstadoSesion.COMPLETADA, RigorFocus.PAUSAR, 25 * 60 + 30, 0, clock.wall, clock.wall, SyncMeta.new(clock.wall)))
    db.retos().insertarSemilla(listOf(RetoInglesEntity("r1", "deadline", "fecha límite", sync = SyncMeta.new(clock.wall))))
    db.retos()
        .insertarIntento(IntentoRetoEntity("i1", "r1", clock.wall, ModalidadReto.ESCRITURA, "deadline", true, null, sync = SyncMeta.new(clock.wall)))
    repo.auditar(clock.ahora(), lunes, TipoEvento.MANIPULACION, motivo = "prueba")
    Unit
  }

  @After fun tearDown() = db.close()

  @Test
  fun `el dia en curso no se cierra`() = runBlocking {
    assertEquals(0, resumen.cerrarDiasPendientes())
    assertTrue(db.resumenes().fechasCerradas().isEmpty())
  }

  @Test
  fun `al empezar el dia siguiente se cierra el anterior una sola vez`() = runBlocking {
    clock.avanzarMin(24 * 60)
    assertEquals(1, resumen.cerrarDiasPendientes())
    assertEquals(0, resumen.cerrarDiasPendientes())

    val r = db.resumenes().desde(lunes).single()
    assertEquals(lunes, r.fechaLogica)
    assertTrue(r.rutinaOk)
    assertFalse(r.checkinATiempo)
    assertFalse(r.modoEstricto)
    assertEquals(1, r.tareasVerificadas)
    assertEquals(2, r.tareasTotales)
    assertEquals(25, r.minutosFoco)
    assertEquals(1, r.retosAprobados)
    assertEquals(0, r.strikes)
    assertEquals(1, r.manipulaciones)
    assertEquals(42, r.minutosEntretenimiento)
    assertEquals(clock.wall, r.cerradoEn)
    // El rango de uso es el día lógico: de las 04:00 del lunes a las 04:00 del martes.
    val (desde, hasta) = rangoUso!!
    assertEquals(24 * 60 * 60_000L, hasta - desde)
    assertEquals(repo.inicioDia(lunes), desde)
  }

  @Test
  fun `sin permiso de uso los minutos de ocio quedan vacios`() = runBlocking {
    minutosUso = null
    clock.avanzarMin(24 * 60)
    resumen.cerrarDiasPendientes()
    assertNull(db.resumenes().desde(lunes).single().minutosEntretenimiento)
  }

  @Test
  fun `las metricas suman los dias cerrados del rango`() = runBlocking {
    clock.avanzarMin(2 * 24 * 60) // miércoles: el martes no tuvo actividad y no se cierra
    val m = metricas.metricas(7)
    assertEquals(1, m.diasCerrados)
    assertEquals(1, m.rutinasCumplidas)
    assertEquals(1, m.tareasVerificadas)
    assertEquals(2, m.tareasTotales)
    assertEquals(25, m.minutosFoco)
    assertEquals(1, m.retosAprobados)
    assertEquals(1, m.manipulaciones)
    assertEquals(0, m.diasLimpios)
    assertEquals(42, m.minutosEntretenimiento)
    assertEquals(lunes, m.resumenes.single().fechaLogica)
  }

  @Test
  fun `sin dias cerrados las metricas vienen vacias`() = runBlocking {
    val m = metricas.metricas(7)
    assertEquals(0, m.diasCerrados)
    assertNull(m.minutosEntretenimiento)
    assertTrue(m.resumenes.isEmpty())
  }
}
