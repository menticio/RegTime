package com.regtime.domain.recordatorio

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.regtime.data.db.AppDatabase
import com.regtime.data.db.entities.CategoriaTarea
import com.regtime.data.db.entities.RespuestaRecordatorio
import com.regtime.data.db.entities.TipoValidacion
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RecordatorioServiceTest {
  private lateinit var db: AppDatabase
  private val clock = FakeClock(LocalDateTime.of(2026, 12, 14, 14, 0)) // TARDE_NOCHE sin jornada
  private lateinit var repo: DaySnapshotRepository
  private lateinit var dia: DiaService
  private lateinit var servicio: RecordatorioService

  @Before
  fun setUp() {
    db =
        Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    repo = DaySnapshotRepository(db, clock) { emptySet() }
    dia = DiaService(db, repo)
    servicio = RecordatorioService(db, repo, dia)
  }

  @After fun tearDown() = db.close()

  private fun empresa(titulo: String, tipo: TipoValidacion = TipoValidacion.CONFIRMACION) = runBlocking {
    dia.agregarTareaAdHoc(
        TareaNueva(titulo, CategoriaTarea.EMPRESA, tipo, false, minutosRequeridos = 30.takeIf { tipo == TipoValidacion.FOCUS_TIMER }))
  }

  @Test
  fun `avisa una vez por intervalo y marca ignorado el aviso sin respuesta`() = runBlocking {
    val t = empresa("Enviar reporte")
    assertEquals(t.id, servicio.quizasRecordar(repo.snapshot())?.id)
    assertNull(servicio.quizasRecordar(repo.snapshot()))

    clock.avanzarMin(45)
    assertEquals(t.id, servicio.quizasRecordar(repo.snapshot())?.id)
    val respuestas = db.recordatorios().delDia(repo.resolverDia().fecha).map { it.respuesta }
    assertEquals(listOf(RespuestaRecordatorio.IGNORADO, null), respuestas)
  }

  @Test
  fun `responder SI confirma y POSPONER pospone`() = runBlocking {
    val tareas = listOf(empresa("A"), empresa("B"))
    val avisada = servicio.quizasRecordar(repo.snapshot())!!
    val otra = tareas.first { it.id != avisada.id }
    assertEquals(EstadoTarea.VERIFICADA, servicio.responder(avisada.id, RespuestaRecordatorio.SI))
    assertEquals(RespuestaRecordatorio.SI, db.recordatorios().ultimo(avisada.id)!!.respuesta)
    assertEquals(EstadoTarea.POSPUESTA, servicio.responder(otra.id, RespuestaRecordatorio.POSPONER))
  }

  @Test
  fun `SI sobre una tarea de foco pide abrir su flujo`() = runBlocking {
    val f = empresa("Diseño", TipoValidacion.FOCUS_TIMER)
    val e = assertThrows(ReglaException::class.java) { runBlocking { servicio.responder(f.id, RespuestaRecordatorio.SI) } }
    assertEquals(ReglaException.REGLA, e.code)
  }

  @Test
  fun `no avisa fuera de jornada y tarde`() = runBlocking {
    empresa("A")
    clock.avanzarMin(10 * 60) // 00:00: DESCANSO con límite 23:00
    assertNull(servicio.quizasRecordar(repo.snapshot()))
    Unit
  }

}
