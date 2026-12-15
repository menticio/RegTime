package com.regtime.domain.strikes

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.regtime.core.time.Deadline
import com.regtime.data.db.AppDatabase
import com.regtime.data.db.entities.AlcanceBloqueo
import com.regtime.data.db.entities.AppClasificadaEntity
import com.regtime.data.db.entities.OrigenConcesion
import com.regtime.data.db.entities.SyncMeta
import com.regtime.data.db.entities.TipoEvento
import com.regtime.data.repo.DaySnapshotRepository
import com.regtime.domain.access.Concesiones
import com.regtime.domain.dia.DiaService
import com.regtime.domain.dia.ReglaException
import com.regtime.domain.gatekeeper.Accion
import com.regtime.domain.gatekeeper.CategoriaApp
import com.regtime.domain.gatekeeper.GatekeeperEngine
import com.regtime.domain.gatekeeper.ReasonCode
import com.regtime.domain.metricas.ResumenService
import com.regtime.testutil.FakeClock
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class StrikeServiceTest {
  private lateinit var db: AppDatabase
  // Lunes 18:00: el ocio está disponible (sin rutina ni tareas, retos apagados).
  private val clock = FakeClock(LocalDateTime.of(2026, 12, 14, 18, 0))
  private lateinit var repo: DaySnapshotRepository
  private lateinit var strikes: StrikeService
  private val lunes = LocalDate.of(2026, 12, 14)

  @Before
  fun setUp(): Unit = runBlocking {
    db =
        Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    repo = DaySnapshotRepository(db, clock) { emptySet() }
    strikes = StrikeService(db, repo)
    repo.asegurarPerfilPorDefecto()
    db.apps()
        .upsertAll(
            listOf(
                AppClasificadaEntity(JUEGO, "Juego", CategoriaApp.ENTRETENIMIENTO, sync = SyncMeta.new(clock.wall)),
                AppClasificadaEntity(NAVEGADOR, "Navegador", CategoriaApp.NEUTRA, esRiesgoVisual = true, sync = SyncMeta.new(clock.wall))))
    Unit
  }

  @After fun tearDown() = db.close()

  private suspend fun accion(pkg: String) = GatekeeperEngine.evaluar(repo.snapshot(), pkg)

  @Test
  fun `dos advertencias y al tercero enfriamiento sobre el ocio y la app infractora`() = runBlocking {
    val concesion = Concesiones.crear(db, repo, clock.ahora(), lunes, 30, OrigenConcesion.DIRECTA, JUEGO)

    assertNull(strikes.registrar(NAVEGADOR, 0.91).alcance)
    clock.avanzarMin(1)
    assertNull(strikes.registrar(NAVEGADOR, 0.95).alcance)
    assertEquals(Accion.PERMITIR, accion(NAVEGADOR).accion)

    clock.avanzarMin(1)
    val tercero = strikes.registrar(NAVEGADOR, 0.97)
    assertEquals(AlcanceBloqueo.ENFRIAMIENTO, tercero.alcance)
    assertEquals(3, tercero.numero)
    assertEquals(clock.wall + 30 * 60_000L, tercero.hastaMs)

    // Fila 1: el ocio y la app infractora (aunque sea NEUTRA) quedan bloqueados.
    val juego = accion(JUEGO)
    assertEquals(Accion.BLOQUEAR, juego.accion)
    assertEquals(ReasonCode.ENFRIAMIENTO, juego.motivo)
    assertEquals(tercero.hastaMs, juego.bloqueadoHastaMs)
    assertEquals(Accion.BLOQUEAR, accion(NAVEGADOR).accion)
    assertEquals(Accion.PERMITIR, accion("com.otra.neutra").accion)
    // La concesión vigente se revocó (RN-10).
    assertTrue(db.concesiones().vigentesDelDia(lunes).none { it.id == concesion.id })
    assertEquals(tercero.hastaMs, DiaService(db, repo).estadoDia().enfriamientoHastaMs)
  }

  @Test
  fun `cambiar la hora no acorta el enfriamiento y al vencer empieza el ciclo 2`() = runBlocking {
    repeat(3) {
      strikes.registrar(NAVEGADOR, 0.9)
      clock.avanzarMin(1)
    }
    clock.wall += 60 * 60_000L // la hora del sistema salta una hora; el monotónico no
    assertEquals(Accion.BLOQUEAR, accion(JUEGO).accion)

    clock.elapsed += 60 * 60_000L
    assertEquals(Accion.PERMITIR_CON_CONCESION_DIRECTA, accion(JUEGO).accion)

    val extendido = strikes.registrar(NAVEGADOR, 0.9)
    assertEquals(2, extendido.ciclo)
    assertEquals(AlcanceBloqueo.EXTENDIDO_DIA, extendido.alcance)
    // Hasta el fin del día lógico: el despertar del martes a las 04:00.
    assertEquals(repo.inicioDia(lunes.plusDays(1)), extendido.hastaMs)
    assertEquals(Accion.BLOQUEAR, accion(JUEGO).accion)
  }

  @Test
  fun `el dia logico siguiente empieza sin strikes y el resumen los cuenta`() = runBlocking {
    repeat(3) { strikes.registrar(NAVEGADOR, 0.9) }
    clock.avanzarMin(11 * 60) // martes 05:00
    assertTrue(strikes.delDia().isEmpty())
    val nuevo = strikes.registrar(NAVEGADOR, 0.9)
    assertEquals(1, nuevo.ciclo)
    assertEquals(1, nuevo.numero)
    assertNull(nuevo.alcance)

    ResumenService(db, repo).cerrarDiasPendientes()
    assertEquals(3, db.resumenes().desde(lunes).first { it.fechaLogica == lunes }.strikes)
  }

  @Test
  fun `reportar un falso positivo no revierte el strike`() = runBlocking {
    repeat(2) { strikes.registrar(NAVEGADOR, 0.9) }
    val tercero = strikes.registrar(NAVEGADOR, 0.9)
    strikes.reportarFalsoPositivo(tercero.id)
    strikes.reportarFalsoPositivo(tercero.id)

    val guardado = db.strikes().porId(tercero.id)!!
    assertTrue(guardado.falsoPositivo)
    assertEquals(2L, guardado.sync.version)
    assertNotNull(guardado.bloqueadoHasta)
    assertEquals(Accion.BLOQUEAR, accion(JUEGO).accion)
    assertEquals(1, db.auditoria().delDia(lunes, 50).count { it.tipo == TipoEvento.STRIKE && it.aEstado == "FALSO_POSITIVO_REPORTADO" })
    val e = assertThrows(ReglaException::class.java) { runBlocking { strikes.reportarFalsoPositivo("no-existe") } }
    assertEquals(ReglaException.NO_ENCONTRADO, e.code)
  }

  private companion object {
    const val JUEGO = "com.juego"
    const val NAVEGADOR = "com.navegador"
  }
}
