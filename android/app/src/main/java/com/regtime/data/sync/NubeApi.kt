package com.regtime.data.sync

import org.json.JSONArray

/** Sesión de Supabase Auth del único usuario. El password nunca se guarda. */
data class SesionNube(
    val accessToken: String,
    val refreshToken: String,
    /** Epoch ms en que vence el access token. */
    val expiraEnMs: Long,
    val email: String,
    val userId: String,
)

class NubeException(val tipo: Tipo, message: String) : Exception(message) {
  enum class Tipo {
    /** Faltan la URL o la clave anónima del proyecto en la compilación. */
    SIN_CONFIGURAR,
    SIN_SESION,
    CREDENCIALES,
    /** Token vencido o revocado: se intenta refrescar una vez. */
    NO_AUTORIZADO,
    /** Sin red o tiempo agotado: se reintenta más tarde. */
    RED,
    /** 5xx, 408 o 429: transitorio. */
    SERVIDOR,
    /** Otro 4xx: esquema remoto desalineado o RLS. */
    RECHAZADO,
  }

  /** Errores transitorios: el worker reintenta con backoff. */
  val reintentable: Boolean
    get() = tipo == Tipo.RED || tipo == Tipo.SERVIDOR
}

/** Puerto hacia Supabase (Auth + PostgREST). La implementación HTTP vive en la capa de plataforma. */
interface NubeApi {
  suspend fun iniciarSesion(email: String, password: String): SesionNube

  suspend fun refrescar(refreshToken: String): SesionNube

  /** Upsert idempotente: ON CONFLICT (user_id, [pk]) actualiza la fila (RNF-10). */
  suspend fun upsert(tabla: String, pk: List<String>, filas: JSONArray, accessToken: String)
}

/** Sesión y estado del último sync, fuera de Room (no se sincronizan). */
interface AlmacenSesion {
  fun sesion(): SesionNube?

  fun guardarSesion(sesion: SesionNube?)

  fun ultimoExitoMs(): Long?

  fun ultimoError(): String?

  fun registrarResultado(exitoMs: Long?, error: String?)
}
