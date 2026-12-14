package com.regtime.domain.access

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.regtime.core.time.TimePoint
import com.regtime.data.db.AppDatabase
import com.regtime.data.db.entities.AppClasificadaEntity
import com.regtime.data.db.entities.CategoriaTarea
import com.regtime.data.db.entities.EstadoSesion
import com.regtime.data.db.entities.SyncMeta
import com.regtime.data.db.entities.TareaEntity
import com.regtime.data.db.entities.TipoValidacion
import com.regtime.data.repo.DaySnapshotRepository
import com.regtime.domain.focus.FocusSessionManager
import com.regtime.domain.gatekeeper.Accion
import com.regtime.domain.gatekeeper.CategoriaApp
import com.regtime.testutil.FakeClock
import java.time.LocalDateTime
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AccessPolicyFocusTest {
  private lateinit var db: AppDatabase
  private val clock = FakeClock(LocalDateTime.of(2026, 12, 14, 10, 0))
  private lateinit var focus: FocusSessionManager
  private lateinit var policy: AccessPolicy

  @Before
  fun setUp(): Unit = runBlocking {
    db =
        Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    val repo = DaySnapshotRepository(db, clock) { setOf("com.launcher") }
    focus = FocusSessionManager(db, repo, clock)
    policy = AccessPolicy(db, repo, focus)

    repo.asegurarPerfilPorDefecto()
    val fecha = repo.resolverDia(TimePoint.from(clock)).fecha
    db.tareas()
        .insertar(
            listOf(
                TareaEntity(
                    id = "t1",
                    fechaLogica = fecha,
                    titulo = "Informe",
                    categoria = CategoriaTarea.EMPRESA,
                    tipoValidacion = TipoValidacion.FOCUS_TIMER,
                    minutosRequeridos = 25,
                    appsPermitidasJson = """["com.notion"]""",
                    sync = SyncMeta.new(clock.wall))))
    db.apps()
        .upsertAll(
            listOf(
                AppClasificadaEntity("com.slack", "Slack", CategoriaApp.TRABAJO, sync = SyncMeta.new(clock.wall)),
                AppClasificadaEntity("com.chat", "Chat", CategoriaApp.NEUTRA, sync = SyncMeta.new(clock.wall))))
    focus.iniciar("t1")
    Unit
  }

  @After fun tearDown() = db.close()

  @Test
  fun `una app fuera de la lista blanca bloquea y pausa la sesion`() = runBlocking {
    assertEquals(Accion.PAUSAR_FOCUS_Y_BLOQUEAR, policy.decidir("com.chat").accion)
    assertEquals(EstadoSesion.PAUSADA_POR_APP, focus.vista()!!.sesion.estado)
  }

  @Test
  fun `volver a la lista dura, a TRABAJO o a la lista blanca reanuda`() = runBlocking {
    for (permitida in listOf("com.launcher", "com.slack", "com.notion")) {
      policy.decidir("com.chat")
      assertEquals(Accion.PERMITIR, policy.decidir(permitida).accion)
      assertEquals(permitida, EstadoSesion.ACTIVA, focus.vista()!!.sesion.estado)
    }
    assertEquals(3, focus.vista()!!.sesion.interrupcionesApp)
  }
}
