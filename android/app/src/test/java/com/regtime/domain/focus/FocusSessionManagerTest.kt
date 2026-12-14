package com.regtime.domain.focus

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.regtime.core.time.TimePoint
import com.regtime.data.db.AppDatabase
import com.regtime.data.db.entities.CategoriaTarea
import com.regtime.data.db.entities.EstadoSesion
import com.regtime.data.db.entities.RigorFocus
import com.regtime.data.db.entities.SyncMeta
import com.regtime.data.db.entities.TareaEntity
import com.regtime.data.db.entities.TipoValidacion
import com.regtime.data.repo.DaySnapshotRepository
import com.regtime.domain.dia.ReglaException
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
class FocusSessionManagerTest {
  private lateinit var db: AppDatabase
  private val clock = FakeClock(LocalDateTime.of(2026, 12, 14, 10, 0))
  private lateinit var repo: DaySnapshotRepository

  @Before
  fun setUp() {
    db =
        Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    repo = DaySnapshotRepository(db, clock) { emptySet() }
  }

  @After fun tearDown() = db.close()

  /** Cada instancia equivale a un proceso: su memoria de intervalos adoptados se pierde al morir. */
  private fun proceso() = FocusSessionManager(db, repo, clock)

  private fun tarea(id: String = "t1", minutos: Int = 25, rigor: RigorFocus? = null): String = runBlocking {
    val perfil = repo.asegurarPerfilPorDefecto()
    if (rigor != null) db.perfiles().upsert(perfil.copy(rigorFocus = rigor))
    val fecha = repo.resolverDia(TimePoint.from(clock)).fecha
    db.tareas()
        .insertar(
            listOf(
                TareaEntity(
                    id = id,
                    fechaLogica = fecha,
                    titulo = "Informe",
                    categoria = CategoriaTarea.EMPRESA,
                    tipoValidacion = TipoValidacion.FOCUS_TIMER,
                    minutosRequeridos = minutos,
                    sync = SyncMeta.new(clock.wall))))
    id
  }

  @Test
  fun `flujo completo hasta verificar la tarea`() = runBlocking {
    val f = proceso()
    f.iniciar(tarea())
    assertEquals(EstadoTarea.EN_PROGRESO, db.tareas().porId("t1")!!.estado)

    clock.avanzarMin(10)
    assertThrows(ReglaException::class.java) { runBlocking { f.cerrar("avance") } }

    clock.avanzarMin(15)
    val v = f.vista()!!
    assertEquals(EstadoSesion.LISTA_PARA_CIERRE, v.sesion.estado)
    assertEquals(25 * 60L, v.segundosValidos)

    assertEquals(EstadoTarea.VERIFICADA, f.cerrar("Terminé el informe"))
    assertNull(f.vista())
    assertEquals(EstadoTarea.VERIFICADA, db.tareas().porId("t1")!!.estado)
  }

  @Test
  fun `rigor PAUSAR conserva el acumulado y no cuenta el tiempo en la app prohibida`() = runBlocking {
    val f = proceso()
    f.iniciar(tarea())
    clock.avanzarMin(10)
    f.alInfringir("com.video")
    assertEquals(EstadoSesion.PAUSADA_POR_APP, f.vista()!!.sesion.estado)

    clock.avanzarMin(5)
    f.alVolverAPermitida()
    clock.avanzarMin(5)
    val v = f.vista()!!
    assertEquals(EstadoSesion.ACTIVA, v.sesion.estado)
    assertEquals(15 * 60L, v.segundosValidos)
    assertEquals(1, v.sesion.interrupcionesApp)
  }

  @Test
  fun `rigor REINICIAR vuelve el acumulado a cero`() = runBlocking {
    val f = proceso()
    f.iniciar(tarea(rigor = RigorFocus.REINICIAR))
    clock.avanzarMin(10)
    f.alInfringir("com.video")
    assertEquals(0L, f.vista()!!.segundosValidos)

    f.alVolverAPermitida()
    clock.avanzarMin(3)
    assertEquals(3 * 60L, f.vista()!!.segundosValidos)
  }

  @Test
  fun `muerte del proceso a mitad de sesion conserva el tiempo hasta el ultimo latido`() = runBlocking {
    val antes = proceso()
    antes.iniciar(tarea())
    clock.avanzarMin(5)
    antes.tick() // último latido antes de morir

    clock.avanzarMin(3) // proceso muerto: este tiempo no cuenta
    val despues = proceso()
    assertEquals(5 * 60L, despues.vista()!!.segundosValidos)

    clock.avanzarMin(2)
    assertEquals(7 * 60L, despues.vista()!!.segundosValidos)
  }

  @Test
  fun `reinicio del dispositivo usa el reloj de pared hasta el ultimo latido`() = runBlocking {
    val antes = proceso()
    antes.iniciar(tarea())
    clock.avanzarMin(5)
    antes.tick()

    clock.reiniciarDispositivo(apagadoMs = 60_000)
    val despues = proceso()
    assertEquals(5 * 60L, despues.vista()!!.segundosValidos)
    clock.avanzarMin(1)
    assertEquals(6 * 60L, despues.vista()!!.segundosValidos)
  }

  @Test
  fun `sin retomar en 30 minutos la sesion queda abandonada y la tarea pendiente`() = runBlocking {
    val antes = proceso()
    antes.iniciar(tarea())
    clock.avanzarMin(1)
    antes.tick()

    clock.avanzarMin(31)
    assertNull(proceso().vista())
    val estado = db.query("SELECT estado FROM sesiones_foco", null).use { it.moveToFirst(); it.getString(0) }
    assertEquals(EstadoSesion.ABANDONADA.name, estado)
    assertEquals(EstadoTarea.PENDIENTE, db.tareas().porId("t1")!!.estado)
  }

  @Test
  fun `solo puede haber una sesion viva`() = runBlocking {
    val f = proceso()
    f.iniciar(tarea("t1"))
    tarea("t2")
    val e = assertThrows(ReglaException::class.java) { runBlocking { f.iniciar("t2") } }
    assertEquals(ReglaException.ESTADO_INVALIDO, e.code)
  }

  @Test
  fun `cancelar devuelve la tarea a pendiente`() = runBlocking {
    val f = proceso()
    f.iniciar(tarea())
    clock.avanzarMin(4)
    f.cancelar()
    assertNull(f.vista())
    assertEquals(EstadoTarea.PENDIENTE, db.tareas().porId("t1")!!.estado)
  }
}
