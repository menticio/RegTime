package com.regtime.data.sync

import android.database.Cursor
import androidx.room.withTransaction
import androidx.sqlite.db.SimpleSQLiteQuery
import com.regtime.data.db.AppDatabase
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

data class EstadoSync(
    val configurado: Boolean,
    /** null = sin sesión. */
    val email: String?,
    val pendientes: Int,
    val ultimoExitoMs: Long?,
    val ultimoError: String?,
)

/**
 * Subida dispositivo → nube (ADR-002, Documentation/03 §4.3, RNF-10): lotes de ≤ 500 filas con
 * `version > synced_version`, upsert por clave y marca `synced_version = v` solo si la fila sigue en
 * esa versión (una edición durante el envío queda pendiente). Nunca descarga ni borra en local.
 */
class SyncService(
    private val db: AppDatabase,
    /** null = la compilación no trae URL/clave de Supabase. */
    private val api: NubeApi?,
    private val almacen: AlmacenSesion,
    private val ahoraMs: () -> Long,
) {
  companion object {
    const val LOTE = 500
    /** Margen para refrescar el token antes de que venza. */
    const val MARGEN_TOKEN_MS = 60_000L
    private const val MAX_LOTES_POR_TABLA = 200
  }

  private val mutex = Mutex()

  val configurado: Boolean
    get() = api != null

  suspend fun iniciarSesion(email: String, password: String): EstadoSync {
    val api = api ?: throw NubeException(NubeException.Tipo.SIN_CONFIGURAR, "Falta configurar Supabase en la compilación")
    if (email.isBlank() || password.isEmpty()) throw NubeException(NubeException.Tipo.CREDENCIALES, "Escribe el correo y la contraseña")
    almacen.guardarSesion(api.iniciarSesion(email.trim(), password))
    return estado()
  }

  fun cerrarSesion() = almacen.guardarSesion(null)

  suspend fun estado(): EstadoSync =
      EstadoSync(configurado, almacen.sesion()?.email, pendientes(), almacen.ultimoExitoMs(), almacen.ultimoError())

  suspend fun pendientes(): Int =
      TablasSync.TODAS.sumOf { contar("SELECT COUNT(*) FROM ${it.nombre} WHERE version > synced_version") }

  /** Sube todo lo pendiente. Devuelve las filas subidas por tabla. */
  suspend fun sincronizar(): Map<String, Int> =
      mutex.withLock {
        try {
          val subidas = subirTodo()
          almacen.registrarResultado(ahoraMs(), null)
          subidas
        } catch (e: NubeException) {
          almacen.registrarResultado(almacen.ultimoExitoMs(), e.message)
          throw e
        }
      }

  private suspend fun subirTodo(): Map<String, Int> {
    val api = api ?: throw NubeException(NubeException.Tipo.SIN_CONFIGURAR, "Falta configurar Supabase en la compilación")
    var sesion = almacen.sesion() ?: throw NubeException(NubeException.Tipo.SIN_SESION, "Inicia sesión para respaldar en la nube")
    val subidas = LinkedHashMap<String, Int>()
    for (tabla in TablasSync.TODAS) {
      var total = 0
      var lotes = 0
      while (lotes++ < MAX_LOTES_POR_TABLA) {
        val lote = leerPendientes(tabla)
        if (lote.isEmpty()) break
        sesion = vigente(api, sesion)
        val cuerpo = JSONArray().apply { lote.forEach { put(it.json) } }
        try {
          api.upsert(tabla.nombre, tabla.pk, cuerpo, sesion.accessToken)
        } catch (e: NubeException) {
          if (e.tipo != NubeException.Tipo.NO_AUTORIZADO) throw e
          sesion = refrescar(api, sesion)
          api.upsert(tabla.nombre, tabla.pk, cuerpo, sesion.accessToken)
        }
        marcar(tabla, lote)
        total += lote.size
        if (lote.size < LOTE) break
      }
      if (total > 0) subidas[tabla.nombre] = total
    }
    return subidas
  }

  private suspend fun vigente(api: NubeApi, s: SesionNube): SesionNube =
      if (s.expiraEnMs - MARGEN_TOKEN_MS > ahoraMs()) s else refrescar(api, s)

  private suspend fun refrescar(api: NubeApi, s: SesionNube): SesionNube =
      try {
        api.refrescar(s.refreshToken).also(almacen::guardarSesion)
      } catch (e: NubeException) {
        if (e.tipo == NubeException.Tipo.CREDENCIALES || e.tipo == NubeException.Tipo.NO_AUTORIZADO) {
          almacen.guardarSesion(null)
          throw NubeException(NubeException.Tipo.SIN_SESION, "La sesión venció: vuelve a iniciar sesión")
        }
        throw e
      }

  private class Fila(val json: JSONObject, val pk: List<Any?>, val version: Long)

  private fun leerPendientes(tabla: TablaSync): List<Fila> =
      db.query(SimpleSQLiteQuery("SELECT * FROM ${tabla.nombre} WHERE version > synced_version ORDER BY rowid LIMIT $LOTE"))
          .use { c ->
            val filas = ArrayList<Fila>()
            while (c.moveToNext()) {
              val json = JSONObject()
              for (i in 0 until c.columnCount) {
                val nombre = c.getColumnName(i)
                // synced_version es estado local del sync; la nube guarda version para auditar.
                if (nombre != "synced_version") json.put(nombre, valor(c, i))
              }
              filas += Fila(json, tabla.pk.map { json.opt(it) }, json.getLong("version"))
            }
            filas
          }

  private fun valor(c: Cursor, i: Int): Any =
      when (c.getType(i)) {
        Cursor.FIELD_TYPE_NULL -> JSONObject.NULL
        Cursor.FIELD_TYPE_INTEGER -> c.getLong(i)
        Cursor.FIELD_TYPE_FLOAT -> c.getDouble(i)
        else -> c.getString(i)
      }

  private suspend fun marcar(tabla: TablaSync, filas: List<Fila>) {
    val donde = tabla.pk.joinToString(" AND ") { "$it = ?" }
    val sql = "UPDATE ${tabla.nombre} SET synced_version = ? WHERE $donde AND version = ?"
    db.withTransaction {
      val escritura = db.openHelper.writableDatabase
      filas.forEach { f ->
        val args = ArrayList<Any?>().apply {
          add(f.version)
          addAll(f.pk)
          add(f.version)
        }
        escritura.execSQL(sql, args.toTypedArray())
      }
    }
  }

  private fun contar(sql: String): Int = db.query(SimpleSQLiteQuery(sql)).use { if (it.moveToFirst()) it.getInt(0) else 0 }
}
