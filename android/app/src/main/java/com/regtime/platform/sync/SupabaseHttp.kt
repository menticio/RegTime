package com.regtime.platform.sync

import com.regtime.data.sync.NubeApi
import com.regtime.data.sync.NubeException
import com.regtime.data.sync.SesionNube
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Supabase por HTTP sin SDK: Auth (GoTrue) para la sesión y PostgREST para el upsert. Solo usa la
 * clave anónima; la `service_role` nunca entra en la app (ADR-004).
 */
class SupabaseHttp(private val url: String, private val anonKey: String, private val ahoraMs: () -> Long) : NubeApi {

  companion object {
    private const val TIMEOUT_CONEXION_MS = 15_000
    private const val TIMEOUT_LECTURA_MS = 30_000

    /** Configuración de la compilación; null si falta (sync desactivado). */
    fun desdeConfig(url: String, anonKey: String, ahoraMs: () -> Long): SupabaseHttp? =
        if (url.isBlank() || anonKey.isBlank()) null else SupabaseHttp(url.trimEnd('/'), anonKey, ahoraMs)
  }

  override suspend fun iniciarSesion(email: String, password: String): SesionNube =
      token("password", JSONObject().put("email", email).put("password", password))

  override suspend fun refrescar(refreshToken: String): SesionNube =
      token("refresh_token", JSONObject().put("refresh_token", refreshToken))

  override suspend fun upsert(tabla: String, pk: List<String>, filas: JSONArray, accessToken: String) {
    val conflicto = URLEncoder.encode((listOf("user_id") + pk).joinToString(","), "UTF-8")
    val (codigo, texto) =
        post(
            "$url/rest/v1/$tabla?on_conflict=$conflicto",
            filas.toString(),
            mapOf("Authorization" to "Bearer $accessToken", "Prefer" to "resolution=merge-duplicates,return=minimal"))
    if (codigo in 200..299) return
    throw error(codigo, texto, "No se pudo subir $tabla")
  }

  private suspend fun token(grant: String, cuerpo: JSONObject): SesionNube {
    val (codigo, texto) = post("$url/auth/v1/token?grant_type=$grant", cuerpo.toString(), emptyMap())
    if (codigo !in 200..299) {
      if (codigo == 400 || codigo == 401) {
        throw NubeException(NubeException.Tipo.CREDENCIALES, if (grant == "password") "Correo o contraseña incorrectos" else mensaje(texto))
      }
      throw error(codigo, texto, "No se pudo iniciar sesión")
    }
    val j = JSONObject(texto)
    val usuario = j.getJSONObject("user")
    return SesionNube(
        accessToken = j.getString("access_token"),
        refreshToken = j.getString("refresh_token"),
        expiraEnMs = ahoraMs() + j.optLong("expires_in", 3600) * 1000,
        email = usuario.optString("email"),
        userId = usuario.getString("id"),
    )
  }

  private fun error(codigo: Int, texto: String, prefijo: String): NubeException {
    val tipo =
        when {
          codigo == 401 -> NubeException.Tipo.NO_AUTORIZADO
          codigo == 408 || codigo == 429 || codigo >= 500 -> NubeException.Tipo.SERVIDOR
          // 4xx: esquema remoto desalineado o RLS; reintentar no lo arregla.
          else -> NubeException.Tipo.RECHAZADO
        }
    return NubeException(tipo, "$prefijo (HTTP $codigo): ${mensaje(texto)}")
  }

  private fun mensaje(texto: String): String =
      runCatching {
            val j = JSONObject(texto)
            j.optString("message").ifBlank { j.optString("error_description") }.ifBlank { j.optString("msg") }
          }
          .getOrNull()
          ?.takeIf { it.isNotBlank() } ?: texto.take(200)

  private suspend fun post(direccion: String, cuerpo: String, cabeceras: Map<String, String>): Pair<Int, String> =
      withContext(Dispatchers.IO) {
        try {
          val conexion = URL(direccion).openConnection() as HttpURLConnection
          try {
            conexion.requestMethod = "POST"
            conexion.connectTimeout = TIMEOUT_CONEXION_MS
            conexion.readTimeout = TIMEOUT_LECTURA_MS
            conexion.doOutput = true
            conexion.setRequestProperty("apikey", anonKey)
            conexion.setRequestProperty("Content-Type", "application/json")
            cabeceras.forEach(conexion::setRequestProperty)
            conexion.outputStream.use { it.write(cuerpo.toByteArray(Charsets.UTF_8)) }
            val codigo = conexion.responseCode
            val flujo = if (codigo < 400) conexion.inputStream else conexion.errorStream
            codigo to (flujo?.bufferedReader()?.use { it.readText() } ?: "")
          } finally {
            conexion.disconnect()
          }
        } catch (e: IOException) {
          throw NubeException(NubeException.Tipo.RED, "Sin conexión con la nube: ${e.message ?: e.javaClass.simpleName}")
        }
      }
}
