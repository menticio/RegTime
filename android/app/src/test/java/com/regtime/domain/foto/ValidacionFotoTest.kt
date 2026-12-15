package com.regtime.domain.foto

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.regtime.data.db.AppDatabase
import com.regtime.data.db.entities.CategoriaTarea
import com.regtime.data.db.entities.TipoValidacion
import com.regtime.data.db.entities.TipoValidacionPaso
import com.regtime.data.repo.DaySnapshotRepository
import com.regtime.domain.dia.DiaService
import com.regtime.domain.dia.PasoNuevo
import com.regtime.domain.dia.ReglaException
import com.regtime.domain.dia.TareaNueva
import com.regtime.domain.gatekeeper.EstadoPaso
import com.regtime.domain.gatekeeper.EstadoTarea
import com.regtime.testutil.FakeClock
import java.time.LocalDateTime
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** RF-07 y CU-03 FA-01: pasos de rutina y tareas validados con foto en vivo + luminancia. */
@RunWith(RobolectricTestRunner::class)
class ValidacionFotoTest {
  private lateinit var db: AppDatabase
  private val clock = FakeClock(LocalDateTime.of(2026, 12, 15, 5, 0))
  private lateinit var dia: DiaService
  private lateinit var tareas: TareaFotoService
  private lateinit var pasoId: String
  private lateinit var tareaId: String

  private val clara = MedicionLuz(120.0, EvaluadorLuz.FOTOGRAMAS)
  private val oscura = MedicionLuz(12.0, EvaluadorLuz.FOTOGRAMAS)

  @Before
  fun setUp(): Unit = runBlocking {
    db =
        Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    val repo = DaySnapshotRepository(db, clock) { emptySet() }
    dia = DiaService(db, repo)
    tareas = TareaFotoService(db, repo)
    dia.guardarPasosRutina(listOf(PasoNuevo(null, "Tender la cama", TipoValidacionPaso.FOTO, null)))
    pasoId = dia.pasosDeHoy().single().paso.id
    tareaId = dia.agregarTareaAdHoc(TareaNueva("Ordenar el escritorio", CategoriaTarea.HABITO, TipoValidacion.FOTO, true)).id
  }

  @After fun tearDown() = db.close()

  private suspend fun registroPaso() = dia.pasosDeHoy().single().registro

  @Test
  fun `un paso FOTO con buena luz queda completado y solo guarda la luminancia`() = runBlocking {
    assertEquals(ResultadoFoto.COMPLETADO, dia.completarPasoConFoto(pasoId, clara))
    val registro = registroPaso()!!
    assertEquals(EstadoPaso.COMPLETADO, registro.estado)
    assertEquals("FOTO", registro.metodoUsado)
    val evidencia = JSONObject(registro.evidenciaJson!!)
    assertEquals(120.0, evidencia.getDouble("luminancia"), 0.001)
    assertEquals(setOf("luminancia"), evidencia.keys().asSequence().toSet())
  }

  @Test
  fun `un paso FOTO no se completa sin foto`() = runBlocking {
    val e = assertThrows(ReglaException::class.java) { runBlocking { dia.completarPaso(pasoId, null) } }
    assertEquals(ReglaException.REGLA, e.code)
  }

  @Test
  fun `con poca luz el paso sigue pendiente y habilita la alternativa`() = runBlocking {
    // Sin una foto fallida la alternativa no está disponible.
    assertThrows(ReglaException::class.java) { runBlocking { dia.completarPaso(pasoId, "Lo hice a oscuras") } }

    assertEquals(ResultadoFoto.BAJA_LUZ, dia.completarPasoConFoto(pasoId, oscura))
    assertEquals(EstadoPaso.PENDIENTE, registroPaso()!!.estado)

    assertEquals(EstadoPaso.PENDIENTE_VALIDACION_TECNICA, dia.completarPaso(pasoId, "Foto a las 6:30"))
    // Más tarde, con luz, el paso pasa a completado.
    assertEquals(ResultadoFoto.COMPLETADO, dia.completarPasoConFoto(pasoId, clara))
    assertEquals(EstadoPaso.COMPLETADO, registroPaso()!!.estado)
  }

  @Test
  fun `una tarea FOTO con buena luz queda verificada`() = runBlocking {
    assertEquals(ResultadoFoto.VERIFICADA, tareas.completar(tareaId, clara))
    val tarea = db.tareas().porId(tareaId)!!
    assertEquals(EstadoTarea.VERIFICADA, tarea.estado)
    assertEquals("FOTO", JSONObject(tarea.evidenciaJson!!).getString("metodo"))
  }

  @Test
  fun `una tarea FOTO con poca luz admite la alternativa y luego la foto`() = runBlocking {
    assertThrows(ReglaException::class.java) { runBlocking { tareas.alternativa(tareaId, "La ordené") } }
    assertEquals(ResultadoFoto.BAJA_LUZ, tareas.completar(tareaId, oscura))
    assertEquals(EstadoTarea.PENDIENTE, db.tareas().porId(tareaId)!!.estado)
    assertEquals(ResultadoFoto.PENDIENTE_VALIDACION_TECNICA, tareas.alternativa(tareaId, "La ordené"))
    assertEquals(ResultadoFoto.VERIFICADA, tareas.completar(tareaId, clara))
    assertTrue(JSONObject(db.tareas().porId(tareaId)!!.evidenciaJson!!).has("alternativa"))
  }

  @Test
  fun `una tarea de otro tipo no se valida con foto`() = runBlocking {
    val otra = dia.agregarTareaAdHoc(TareaNueva("Llamar", CategoriaTarea.EMPRESA, TipoValidacion.CONFIRMACION, false)).id
    val e = assertThrows(ReglaException::class.java) { runBlocking { tareas.completar(otra, clara) } }
    assertFalse(e.message.isNullOrBlank())
  }
}
