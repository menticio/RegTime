package com.regtime.data.sync

import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * El esquema de Supabase (supabase/migrations) debe tener, por tabla sincronizada, las columnas de
 * Room menos synced_version y más user_id; si no, el upsert de PostgREST fallaría en producción.
 */
@RunWith(RobolectricTestRunner::class)
class SupabaseMigracionTest {
  /** Último esquema exportado de Room. */
  private val room =
      File("schemas/com.regtime.data.db.AppDatabase")
          .listFiles { f -> f.name.endsWith(".json") }!!
          .maxBy { it.nameWithoutExtension.toInt() }
          .let { JSONObject(it.readText()).getJSONObject("database") }
  private val sql =
      File("../../supabase/migrations").listFiles { f -> f.name.endsWith(".sql") }!!.sortedBy { it.name }.joinToString("\n") { it.readText() }

  private fun columnasRoom(): Map<String, Set<String>> {
    val entidades = room.getJSONArray("entities")
    return (0 until entidades.length()).associate { i ->
      val e = entidades.getJSONObject(i)
      val campos = e.getJSONArray("fields")
      e.getString("tableName") to (0 until campos.length()).map { campos.getJSONObject(it).getString("columnName") }.toSet()
    }
  }

  private fun columnasNube(): Map<String, Set<String>> =
      Regex("""create table public\.(\w+) \((.*?)\n\);""", RegexOption.DOT_MATCHES_ALL).findAll(sql).associate { m ->
        m.groupValues[1] to
            m.groupValues[2].lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("primary key") }.map { it.substringBefore(' ') }.toSet()
      }

  @Test
  fun `toda tabla con version se sincroniza salvo las zonas`() {
    val conVersion = columnasRoom().filterValues { "synced_version" in it }.keys
    assertEquals(conVersion - TablasSync.EXCLUIDAS, TablasSync.TODAS.map { it.nombre }.toSet())
  }

  @Test
  fun `la nube tiene las mismas columnas que Room`() {
    val room = columnasRoom()
    val nube = columnasNube()
    assertEquals(TablasSync.TODAS.map { it.nombre }.toSet(), nube.keys)
    TablasSync.TODAS.forEach { t ->
      assertEquals(t.nombre, room.getValue(t.nombre) - "synced_version" + "user_id", nube.getValue(t.nombre))
    }
  }

  @Test
  fun `cada tabla tiene RLS y la clave incluye al usuario`() {
    TablasSync.TODAS.forEach { t ->
      assertTrue(t.nombre, sql.contains("alter table public.${t.nombre} enable row level security;"))
      assertTrue(t.nombre, sql.contains("primary key (user_id, ${t.pk.joinToString(", ")})"))
      assertTrue(t.nombre, sql.contains("revoke all on public.${t.nombre} from anon;"))
    }
  }
}
