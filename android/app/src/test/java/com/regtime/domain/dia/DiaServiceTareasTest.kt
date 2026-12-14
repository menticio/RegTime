package com.regtime.domain.dia

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.regtime.data.db.AppDatabase
import com.regtime.data.db.entities.CategoriaTarea
import com.regtime.data.db.entities.OrigenTarea
import com.regtime.data.db.entities.TipoValidacion
import com.regtime.data.repo.DaySnapshotRepository
import com.regtime.domain.gatekeeper.EstadoTarea
import com.regtime.testutil.FakeClock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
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
class DiaServiceTareasTest {
  private lateinit var db: AppDatabase
  private val clock = FakeClock(LocalDateTime.of(2026, 12, 14, 10, 0))
  private lateinit var dia: DiaService

  @Before
  fun setUp() {
    db =
        Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    dia = DiaService(db, DaySnapshotRepository(db, clock) { emptySet() })
  }

  @After fun tearDown() = db.close()

  private fun nueva(
      titulo: String = "Revisar contrato",
      tipo: TipoValidacion = TipoValidacion.CONFIRMACION,
      requerida: Boolean = false,
      critica: Boolean = false,
      hora: LocalTime? = null,
      minutos: Int? = null,
      apps: List<String> = emptyList(),
  ) = TareaNueva(titulo, CategoriaTarea.EMPRESA, tipo, requerida, critica, hora, minutos, apps)

  @Test
  fun `tarea ad hoc entra en el dia logico actual`() = runBlocking {
    val t = dia.agregarTareaAdHoc(nueva(tipo = TipoValidacion.FOCUS_TIMER, minutos = 30, apps = listOf("com.docs", "com.docs")))
    assertEquals(LocalDate.of(2026, 12, 14), t.fechaLogica)
    assertEquals(OrigenTarea.AD_HOC, t.origen)
    assertEquals("""["com.docs"]""", t.appsPermitidasJson)
    assertEquals(1, dia.tareasDeHoy().size)
  }

  @Test
  fun `una hora limite despues de medianoche cae en la madrugada siguiente`() = runBlocking {
    val t = dia.agregarTareaAdHoc(nueva(hora = LocalTime.of(1, 30)))
    val esperado = LocalDateTime.of(2026, 12, 15, 1, 30).atZone(clock.zone()).toInstant().toEpochMilli()
    assertEquals(esperado, t.horaLimite)
  }

  @Test
  fun `validaciones de tarea ad hoc`() {
    fun falla(t: TareaNueva) = assertThrows(ReglaException::class.java) { runBlocking { dia.agregarTareaAdHoc(t) } }
    falla(nueva(titulo = " "))
    falla(nueva(tipo = TipoValidacion.FOCUS_TIMER, minutos = 0))
    falla(nueva(critica = true))
    falla(nueva(hora = LocalTime.of(9, 0))) // ya pasó
    falla(nueva(tipo = TipoValidacion.UBICACION))
  }

  @Test
  fun `superar la hora limite la marca VENCIDA y confirmarla despues la deja tardia`() = runBlocking {
    val t = dia.agregarTareaAdHoc(nueva(critica = true, hora = LocalTime.of(11, 0)))
    clock.avanzarMin(61)
    assertEquals(EstadoTarea.VENCIDA, dia.tareasDeHoy().single().estado)

    assertEquals(EstadoTarea.VERIFICADA, dia.confirmarTarea(t.id, null))
    assertEquals(true, db.tareas().porId(t.id)!!.esTardia)
  }

  @Test
  fun `posponer respeta el cupo diario y las tareas requeridas`() = runBlocking {
    val a = dia.agregarTareaAdHoc(nueva(titulo = "A"))
    val b = dia.agregarTareaAdHoc(nueva(titulo = "B"))
    val requerida = dia.agregarTareaAdHoc(nueva(titulo = "C", requerida = true))

    assertThrows(ReglaException::class.java) { runBlocking { dia.posponerTarea(requerida.id, "mañana") } }
    assertEquals(EstadoTarea.POSPUESTA, dia.posponerTarea(a.id, "Esperando al cliente"))
    val e = assertThrows(ReglaException::class.java) { runBlocking { dia.posponerTarea(b.id, "otra") } }
    assertEquals(ReglaException.REGLA, e.code)
    assertEquals("Esperando al cliente", db.tareas().porId(a.id)!!.motivoPosposicion)
  }

  @Test
  fun `las tareas FOCUS_TIMER no se confirman a mano`() = runBlocking {
    val t = dia.agregarTareaAdHoc(nueva(tipo = TipoValidacion.FOCUS_TIMER, minutos = 20))
    assertThrows(ReglaException::class.java) { runBlocking { dia.confirmarTarea(t.id, "listo") } }
    assertNull(db.tareas().porId(t.id)!!.completadaEn)
  }
}
