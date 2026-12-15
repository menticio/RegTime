package com.regtime.data.db

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MigracionesTest {

  @get:Rule
  val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

  @Test
  fun `v1 a v2 conserva los datos y crea las tablas de foco y recordatorios`() {
    helper.createDatabase(DB, 1).use { db ->
      // El callback de la v1 crea este índice parcial: la migración debe convivir con él.
      db.execSQL(
          "CREATE UNIQUE INDEX IF NOT EXISTS uq_pasos_orden_activo ON pasos_rutina (perfil_id, orden) " +
              "WHERE activo = 1 AND deleted_at IS NULL")
      db.execSQL(
          "INSERT INTO perfiles_horarios (id, nombre, dias_semana, es_predeterminado, hora_despertar, " +
              "hora_limite_noche, min_tareas, max_tareas, rigor_focus, intervalo_recordatorio_min, " +
              "duracion_concesion_min, enfriamiento_min_strike3, retos_ingles_habilitados, created_at, updated_at, " +
              "version, synced_version) VALUES ('p1', 'General', 127, 1, '04:00', '23:00', 3, 5, 'PAUSAR', 45, 30, 30, 0, 1, 1, 1, 0)")
    }

    helper.runMigrationsAndValidate(DB, 2, true).use { db ->
      db.query("SELECT nombre FROM perfiles_horarios").use {
        it.moveToFirst()
        assertEquals("General", it.getString(0))
      }
      for (tabla in listOf("sesiones_foco", "intervalos_foco", "recordatorios_obligacion")) {
        db.query("SELECT COUNT(*) FROM $tabla").use {
          it.moveToFirst()
          assertEquals(0, it.getInt(0))
        }
      }
    }
  }

  @Test
  fun `v2 a v3 crea zonas_wifi con borrado en cascada`() {
    helper.createDatabase(DB, 2).use { db ->
      db.execSQL(
          "INSERT INTO zonas_contexto (id, nombre, tipo_contexto, radio_metros, created_at, updated_at, version, " +
              "synced_version) VALUES ('z1', 'Casa', 'CASA', 150, 1, 1, 1, 0)")
    }
    helper.runMigrationsAndValidate(DB, 3, true).use { db ->
      db.execSQL("PRAGMA foreign_keys = ON")
      db.execSQL("INSERT INTO zonas_wifi (zona_id, ssid) VALUES ('z1', 'MiCasa')")
      db.execSQL("DELETE FROM zonas_contexto WHERE id = 'z1'")
      db.query("SELECT COUNT(*) FROM zonas_wifi").use {
        it.moveToFirst()
        assertEquals(0, it.getInt(0))
      }
    }
  }

  @Test
  fun `v3 a v4 crea el banco de retos con termino unico y conserva las concesiones`() {
    helper.createDatabase(DB, 3).use { db ->
      db.execSQL(
          "INSERT INTO concesiones_ocio (id, fecha_logica, desde, hasta, hasta_elapsed, boot_count, origen, " +
              "created_at, updated_at, version, synced_version) VALUES ('c1', '2026-12-15', 1, 2, 2, 1, 'DIRECTA', 1, 1, 1, 0)")
    }
    helper.runMigrationsAndValidate(DB, 4, true).use { db ->
      db.execSQL(
          "INSERT INTO retos_ingles (id, termino, significado_o_pista, created_at, updated_at) VALUES ('r1', 'deadline', 'fecha límite', 1, 1)")
      db.execSQL(
          "INSERT OR IGNORE INTO retos_ingles (id, termino, significado_o_pista, created_at, updated_at) " +
              "VALUES ('r2', 'deadline', 'otra', 1, 1)")
      db.execSQL(
          "INSERT INTO intentos_reto (id, reto_id, ocurrido_en, modalidad, aprobado, concesion_id, created_at, updated_at) " +
              "VALUES ('i1', 'r1', 1, 'ESCRITURA', 1, 'c1', 1, 1)")
      db.query("SELECT COUNT(*), MIN(caja_leitner), MIN(modalidad_preferida) FROM retos_ingles").use {
        it.moveToFirst()
        assertEquals(1, it.getInt(0))
        assertEquals(1, it.getInt(1))
        assertEquals("ESCRITURA", it.getString(2))
      }
      db.query("SELECT COUNT(*) FROM concesiones_ocio").use {
        it.moveToFirst()
        assertEquals(1, it.getInt(0))
      }
    }
  }

  @Test
  fun `v4 a v5 crea resumen_jornada`() {
    helper.createDatabase(DB, 4).close()
    helper.runMigrationsAndValidate(DB, 5, true).use { db ->
      db.execSQL(
          "INSERT INTO perfiles_horarios (id, nombre, dias_semana, es_predeterminado, hora_despertar, hora_limite_noche, " +
              "min_tareas, max_tareas, rigor_focus, intervalo_recordatorio_min, duracion_concesion_min, " +
              "enfriamiento_min_strike3, retos_ingles_habilitados, created_at, updated_at) " +
              "VALUES ('p1', 'General', 127, 1, '04:00', '23:00', 3, 5, 'PAUSAR', 30, 30, 30, 0, 1, 1)")
      db.execSQL(
          "INSERT INTO resumen_jornada (fecha_logica, perfil_id, checkin_a_tiempo, modo_estricto, rutina_ok, " +
              "tareas_verificadas, tareas_totales, minutos_foco, retos_aprobados, strikes, manipulaciones, cerrado_en, " +
              "created_at, updated_at) VALUES ('2026-12-14', 'p1', 1, 0, 1, 2, 3, 50, 1, 0, 0, 1, 1, 1)")
      db.query("SELECT version, synced_version, minutos_entretenimiento FROM resumen_jornada").use {
        it.moveToFirst()
        assertEquals(1, it.getInt(0))
        assertEquals(0, it.getInt(1))
        assertTrue(it.isNull(2))
      }
    }
  }

  @Test
  fun `v5 a v6 crea eventos_strike`() {
    helper.createDatabase(DB, 5).close()
    helper.runMigrationsAndValidate(DB, 6, true).use { db ->
      db.execSQL(
          "INSERT INTO eventos_strike (id, fecha_logica, numero_strike, package_name, puntuacion_modelo, ocurrido_en, " +
              "created_at, updated_at) VALUES ('s1', '2026-12-15', 1, 'com.x', 0.93, 1, 1, 1)")
      db.query("SELECT ciclo, reportado_falso_positivo, alcance_bloqueo FROM eventos_strike").use {
        it.moveToFirst()
        assertEquals(1, it.getInt(0))
        assertEquals(0, it.getInt(1))
        assertTrue(it.isNull(2))
      }
    }
  }

  private companion object {
    const val DB = "migracion-test.db"
  }
}
