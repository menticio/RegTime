package com.regtime.data.sync

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.regtime.data.db.AppDatabase
import com.regtime.data.db.entities.AppClasificadaEntity
import com.regtime.data.db.entities.SyncMeta
import com.regtime.data.db.entities.TipoContextoZona
import com.regtime.data.db.entities.ZonaEntity
import com.regtime.data.repo.DaySnapshotRepository
import com.regtime.domain.gatekeeper.CategoriaApp
import com.regtime.testutil.FakeClock
import java.time.LocalDateTime
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SyncServiceTest {
  private lateinit var db: AppDatabase
  private val clock = FakeClock(LocalDateTime.of(2026, 12, 15, 10, 0))

  private class Subida(val tabla: String, val pk: List<String>, val filas: JSONArray, val token: String)

  private inner class ApiFalsa : NubeApi {
    val subidas = ArrayList<Subida>()
    var refrescos = 0
    var rechazarToken: String? = null
    var refrescoFalla = false
    var falloRed = false
    /** Se ejecuta durante el upsert (simula una edición local mientras viaja el lote). */
    var duranteUpsert: (suspend () -> Unit)? = null

    override suspend fun iniciarSesion(email: String, password: String) =
        if (password == "buena") sesion("t1") else throw NubeException(NubeException.Tipo.CREDENCIALES, "Correo o contraseña incorrectos")

    override suspend fun refrescar(refreshToken: String): SesionNube {
      refrescos++
      if (refrescoFalla) throw NubeException(NubeException.Tipo.CREDENCIALES, "refresh inválido")
      return sesion("t${refrescos + 1}")
    }

    override suspend fun upsert(tabla: String, pk: List<String>, filas: JSONArray, accessToken: String) {
      if (falloRed) throw NubeException(NubeException.Tipo.RED, "sin red")
      if (accessToken == rechazarToken) throw NubeException(NubeException.Tipo.NO_AUTORIZADO, "jwt expired")
      duranteUpsert?.invoke()
      duranteUpsert = null
      subidas += Subida(tabla, pk, filas, accessToken)
    }
  }

  private class AlmacenMemoria : AlmacenSesion {
    var s: SesionNube? = null
    var exito: Long? = null
    var error: String? = null

    override fun sesion() = s

    override fun guardarSesion(sesion: SesionNube?) {
      s = sesion
    }

    override fun ultimoExitoMs() = exito

    override fun ultimoError() = error

    override fun registrarResultado(exitoMs: Long?, error: String?) {
      exito = exitoMs
      this.error = error
    }
  }

  private fun sesion(token: String, expira: Long = clock.wall + 3_600_000) = SesionNube(token, "r-$token", expira, "yo@correo.com", "u1")

  private val api = ApiFalsa()
  private val almacen = AlmacenMemoria()
  private lateinit var sync: SyncService

  @Before
  fun setUp(): Unit = runBlocking {
    db =
        Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    sync = SyncService(db, api, almacen) { clock.wall }
    DaySnapshotRepository(db, clock) { emptySet() }.asegurarPerfilPorDefecto()
    db.apps()
        .upsertAll(
            listOf(
                AppClasificadaEntity("com.juego", "Juego", CategoriaApp.ENTRETENIMIENTO, sync = SyncMeta.new(clock.wall)),
                AppClasificadaEntity("com.slack", "Slack", CategoriaApp.TRABAJO, sync = SyncMeta.new(clock.wall))))
    db.zonas().upsert(ZonaEntity("casa", "Casa", TipoContextoZona.CASA, 4.6, -74.0, 150, SyncMeta.new(clock.wall)))
    sync.iniciarSesion("yo@correo.com", "buena")
    Unit
  }

  @After fun tearDown() = db.close()

  @Test
  fun `sube lo pendiente una sola vez y sin las zonas`() = runBlocking {
    assertEquals(3, sync.pendientes())
    val subidas = sync.sincronizar()
    assertEquals(mapOf("perfiles_horarios" to 1, "apps_clasificadas" to 2), subidas)
    assertEquals(0, sync.pendientes())
    assertTrue(api.subidas.none { it.tabla in TablasSync.EXCLUIDAS })

    val apps = api.subidas.single { it.tabla == "apps_clasificadas" }
    assertEquals(listOf("package_name"), apps.pk)
    val fila = apps.filas.getJSONObject(0)
    assertFalse(fila.has("synced_version"))
    assertEquals(1L, fila.getLong("version"))
    assertTrue(fila.isNull("deleted_at"))

    assertTrue(sync.sincronizar().isEmpty())
    assertEquals(clock.wall, almacen.exito)
    assertNull(almacen.error)
  }

  @Test
  fun `una fila editada mientras viaja el lote queda pendiente`() = runBlocking {
    api.duranteUpsert = {
      val app = db.apps().todas().first { it.packageName == "com.juego" }
      db.apps().upsertAll(listOf(app.copy(categoria = CategoriaApp.NEUTRA, sync = app.sync.touch(clock.wall))))
    }
    sync.sincronizar()
    // perfiles_horarios se subió primero y el hook editó la app durante ese envío: la app sale en v2.
    assertEquals(0, sync.pendientes())
    api.subidas.clear()
    api.duranteUpsert = null

    // Ahora la edición ocurre durante el envío de la propia app.
    val app = db.apps().todas().first { it.packageName == "com.juego" }
    db.apps().upsertAll(listOf(app.copy(etiqueta = "Juego 2", sync = app.sync.touch(clock.wall))))
    api.duranteUpsert = {
      val actual = db.apps().todas().first { it.packageName == "com.juego" }
      db.apps().upsertAll(listOf(actual.copy(etiqueta = "Juego 3", sync = actual.sync.touch(clock.wall))))
    }
    sync.sincronizar()
    assertEquals(1, sync.pendientes())
    sync.sincronizar()
    assertEquals(0, sync.pendientes())
    assertEquals("Juego 3", api.subidas.last().filas.getJSONObject(0).getString("etiqueta"))
  }

  @Test
  fun `refresca el token antes de que venza y tras un 401`() = runBlocking {
    almacen.s = sesion("viejo", expira = clock.wall + 30_000)
    sync.sincronizar()
    assertEquals(1, api.refrescos)
    assertTrue(api.subidas.all { it.token == "t2" })

    db.apps().upsertAll(listOf(AppClasificadaEntity("com.x", "X", CategoriaApp.NEUTRA, sync = SyncMeta.new(clock.wall))))
    api.rechazarToken = "t2"
    sync.sincronizar()
    assertEquals(2, api.refrescos)
    assertEquals("t3", api.subidas.last().token)
    assertEquals("t3", almacen.s!!.accessToken)
  }

  @Test
  fun `si el refresh falla se cierra la sesion`() = runBlocking {
    almacen.s = sesion("viejo", expira = clock.wall - 1)
    api.refrescoFalla = true
    val e = assertThrows(NubeException::class.java) { runBlocking { sync.sincronizar() } }
    assertEquals(NubeException.Tipo.SIN_SESION, e.tipo)
    assertNull(almacen.s)
    assertEquals(e.message, almacen.error)
    assertEquals(3, sync.pendientes())
  }

  @Test
  fun `un fallo de red es reintentable y no marca nada`() = runBlocking {
    api.falloRed = true
    val e = assertThrows(NubeException::class.java) { runBlocking { sync.sincronizar() } }
    assertTrue(e.reintentable)
    assertEquals(3, sync.pendientes())
    assertEquals("sin red", sync.estado().ultimoError)
  }

  @Test
  fun `sin sesion o sin configurar no sube`() = runBlocking {
    sync.cerrarSesion()
    assertNull(sync.estado().email)
    val sinSesion = assertThrows(NubeException::class.java) { runBlocking { sync.sincronizar() } }
    assertEquals(NubeException.Tipo.SIN_SESION, sinSesion.tipo)

    val sinConfig = SyncService(db, null, almacen) { clock.wall }
    assertFalse(sinConfig.estado().configurado)
    val e = assertThrows(NubeException::class.java) { runBlocking { sinConfig.sincronizar() } }
    assertEquals(NubeException.Tipo.SIN_CONFIGURAR, e.tipo)
  }

  @Test
  fun `credenciales incorrectas no guardan sesion`() = runBlocking {
    sync.cerrarSesion()
    val e = assertThrows(NubeException::class.java) { runBlocking { sync.iniciarSesion("yo@correo.com", "mala") } }
    assertEquals(NubeException.Tipo.CREDENCIALES, e.tipo)
    assertNull(almacen.s)
  }
}
