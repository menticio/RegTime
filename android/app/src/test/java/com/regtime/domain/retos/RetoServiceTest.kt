package com.regtime.domain.retos

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.regtime.data.db.AppDatabase
import com.regtime.data.db.entities.AppClasificadaEntity
import com.regtime.data.db.entities.ModalidadReto
import com.regtime.data.db.entities.OrigenConcesion
import com.regtime.data.db.entities.SyncMeta
import com.regtime.data.repo.DaySnapshotRepository
import com.regtime.domain.dia.ReglaException
import com.regtime.domain.gatekeeper.Accion
import com.regtime.domain.gatekeeper.CategoriaApp
import com.regtime.domain.gatekeeper.GatekeeperEngine
import com.regtime.testutil.FakeClock
import java.time.LocalDateTime
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RetoServiceTest {
  private lateinit var db: AppDatabase
  // Lunes 18:00: sin rutina, sin tareas y sin modo estricto → el Gatekeeper pide reto para el ocio.
  private val clock = FakeClock(LocalDateTime.of(2026, 12, 14, 18, 0))
  private lateinit var repo: DaySnapshotRepository
  private var voz = false
  private lateinit var servicio: RetoService

  private val semilla =
      listOf(
          TerminoSemilla("deadline", "fecha límite", "The deadline is Friday."),
          TerminoSemilla("meeting", "reunión", "The meeting starts at ten."),
          TerminoSemilla("budget", "presupuesto", "We are over budget."),
          TerminoSemilla("invoice", "factura", "Send the invoice."),
          TerminoSemilla("follow up", "hacer seguimiento", "I will follow up tomorrow."),
          TerminoSemilla("release", "lanzamiento", null),
      )

  @Before
  fun setUp(): Unit = runBlocking {
    db =
        Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    repo = DaySnapshotRepository(db, clock) { emptySet() }
    servicio = RetoService(db, repo, { semilla }, { voz }, Random(7))
    val perfil = repo.asegurarPerfilPorDefecto()
    db.perfiles().upsert(perfil.copy(retosInglesHabilitados = true))
    db.apps().upsertAll(listOf(AppClasificadaEntity(JUEGO, "Juego", CategoriaApp.ENTRETENIMIENTO, sync = SyncMeta.new(clock.wall))))
    Unit
  }

  @After fun tearDown() = db.close()

  private suspend fun termino(retoId: String) = db.retos().porId(retoId)!!.termino

  @Test
  fun `la semilla se fusiona sin duplicar ni borrar el progreso`() = runBlocking {
    assertEquals(semilla.size, servicio.importarSemilla())
    val reto = db.retos().activos().first()
    db.retos().upsert(reto.copy(caja = 3))
    assertEquals(semilla.size, servicio.importarSemilla())
    assertEquals(3, db.retos().porId(reto.id)!!.caja)
  }

  @Test
  fun `el reto no revela la respuesta y oculta el termino del ejemplo`(): Unit = runBlocking {
    val vista = servicio.solicitar(JUEGO, ModalidadReto.ESCRITURA)
    val termino = termino(vista.retoId)
    assertTrue(vista.opciones.isEmpty())
    assertEquals(1, vista.intento)
    assertNull(vista.pista)
    vista.ejemplo?.let { assertFalse(it.contains(termino, ignoreCase = true)) }
  }

  @Test
  fun `acertar al primer intento crea una concesion RETO y sube de caja`() = runBlocking {
    assertEquals(Accion.PEDIR_RETO, GatekeeperEngine.evaluar(repo.snapshot(), JUEGO).accion)
    val vista = servicio.solicitar(JUEGO, ModalidadReto.ESCRITURA)

    val r = servicio.responder(vista.retoId, termino(vista.retoId).uppercase(), ModalidadReto.ESCRITURA)

    assertTrue(r.aprobado)
    assertEquals(clock.wall + 30 * 60_000L, r.concesionHastaMs)
    assertNull(r.sinConcesion)
    val concesion = db.concesiones().vigentesDelDia(repo.snapshot().fechaLogica).single()
    assertEquals(OrigenConcesion.RETO, concesion.origen)
    assertNull(concesion.packageName)
    val intento = db.retos().intentos(vista.retoId).single()
    assertTrue(intento.aprobado)
    assertEquals(concesion.id, intento.concesionId)
    assertEquals(JUEGO, intento.packageSolicitado)
    assertEquals(2, db.retos().porId(vista.retoId)!!.caja)
    // Regla 11: con la concesión vigente ya no se pide reto.
    assertEquals(Accion.PERMITIR, GatekeeperEngine.evaluar(repo.snapshot(), JUEGO).accion)
  }

  @Test
  fun `dos fallos muestran la respuesta y traen otro termino en SELECCION sin concesion`() = runBlocking {
    val vista = servicio.solicitar(JUEGO, ModalidadReto.ESCRITURA)
    val termino = termino(vista.retoId)

    val primero = servicio.responder(vista.retoId, "zzzz", ModalidadReto.ESCRITURA)
    assertFalse(primero.aprobado)
    assertEquals(EvaluadorReto.pista(termino), primero.pista)
    assertNull(primero.correcta)

    val segundo = servicio.responder(vista.retoId, "zzzz", ModalidadReto.ESCRITURA)
    assertFalse(segundo.aprobado)
    assertEquals(termino, segundo.correcta)
    val siguiente = checkNotNull(segundo.siguiente)
    assertEquals(ModalidadReto.SELECCION, siguiente.modalidad)
    assertNotEquals(vista.retoId, siguiente.retoId)
    assertEquals(RetoService.OPCIONES, siguiente.opciones.size)
    assertTrue(termino(siguiente.retoId) in siguiente.opciones)
    assertEquals(1, db.retos().porId(vista.retoId)!!.caja)
    assertEquals(2, db.retos().intentos(vista.retoId).count { !it.aprobado })
    assertTrue(db.concesiones().vigentesDelDia(repo.snapshot().fechaLogica).isEmpty())
    // El reto viejo ya no se puede responder.
    val e = assertThrows(ReglaException::class.java) {
      runBlocking { servicio.responder(vista.retoId, termino, ModalidadReto.ESCRITURA) }
    }
    assertEquals(ReglaException.ESTADO_INVALIDO, e.code)
  }

  @Test
  fun `acertar tras la pista crea la concesion pero no sube de caja`() = runBlocking {
    val vista = servicio.solicitar(JUEGO, ModalidadReto.ESCRITURA)
    servicio.responder(vista.retoId, "zzzz", ModalidadReto.ESCRITURA)
    val r = servicio.responder(vista.retoId, termino(vista.retoId), ModalidadReto.ESCRITURA)
    assertTrue(r.aprobado)
    assertNotNull(r.concesionHastaMs)
    assertEquals(1, db.retos().porId(vista.retoId)!!.caja)
  }

  @Test
  fun `cambiar de modalidad conserva el termino y el fallo`() = runBlocking {
    val vista = servicio.solicitar(JUEGO, ModalidadReto.ESCRITURA)
    servicio.responder(vista.retoId, "zzzz", ModalidadReto.ESCRITURA)
    val seleccion = servicio.solicitar(JUEGO, ModalidadReto.SELECCION)
    assertEquals(vista.retoId, seleccion.retoId)
    assertEquals(2, seleccion.intento)
    assertNotNull(seleccion.pista)
    // En SELECCION la respuesta tiene que ser una de las opciones.
    val e = assertThrows(ReglaException::class.java) {
      runBlocking { servicio.responder(seleccion.retoId, "otra cosa", ModalidadReto.SELECCION) }
    }
    assertEquals(ReglaException.VALIDACION, e.code)
  }

  @Test
  fun `la practica sin app no crea concesion`() = runBlocking {
    val vista = servicio.solicitar(null, ModalidadReto.ESCRITURA)
    val r = servicio.responder(vista.retoId, termino(vista.retoId), ModalidadReto.ESCRITURA)
    assertTrue(r.aprobado)
    assertNull(r.concesionHastaMs)
    assertNull(r.sinConcesion)
    assertNull(db.retos().intentos(vista.retoId).single().packageSolicitado)
  }

  @Test
  fun `con el ocio bloqueado acertar no crea concesion y dice el motivo`() = runBlocking {
    clock.avanzarMin(5 * 60 + 30) // 23:30: horario de descanso (fila 3)
    val vista = servicio.solicitar(JUEGO, ModalidadReto.ESCRITURA)
    val r = servicio.responder(vista.retoId, termino(vista.retoId), ModalidadReto.ESCRITURA)
    assertTrue(r.aprobado)
    assertNull(r.concesionHastaMs)
    assertEquals("HORARIO_DESCANSO", r.sinConcesion)
  }

  @Test
  fun `sin reconocimiento offline la voz cae a escritura o se rechaza si se pide`() = runBlocking {
    servicio.importarSemilla()
    db.retos().activos().forEach { db.retos().upsert(it.copy(modalidadPreferida = ModalidadReto.VOZ)) }
    assertEquals(ModalidadReto.ESCRITURA, servicio.solicitar(null, null).modalidad)
    val e = assertThrows(ReglaException::class.java) { runBlocking { servicio.solicitar(null, ModalidadReto.VOZ) } }
    assertEquals(ReglaException.REGLA, e.code)
  }

  @Test
  fun `por voz basta una alternativa de la transcripcion`() = runBlocking {
    voz = true
    val vista = servicio.solicitar(null, ModalidadReto.VOZ)
    val termino = termino(vista.retoId)
    val r = servicio.responder(vista.retoId, "something else\nwell $termino I think", ModalidadReto.VOZ)
    assertTrue(r.aprobado)
    assertTrue(db.retos().intentos(vista.retoId).single().respuestaNormalizada!!.contains(EvaluadorReto.normalizar(termino)))
  }

  @Test
  fun `el progreso cuenta terminos por caja y aciertos de hoy`() = runBlocking {
    val vista = servicio.solicitar(null, ModalidadReto.ESCRITURA)
    servicio.responder(vista.retoId, termino(vista.retoId), ModalidadReto.ESCRITURA)
    val p = servicio.progreso()
    assertEquals(semilla.size, p.total)
    assertEquals(listOf(semilla.size - 1, 1, 0, 0, 0), p.porCaja)
    assertEquals(1, p.aciertosHoy)
  }

  private companion object {
    const val JUEGO = "com.juego"
  }
}
