package com.regtime.platform.sync

import android.content.Context
import com.regtime.data.sync.AlmacenSesion
import com.regtime.data.sync.SesionNube

/**
 * Tokens de Supabase en preferencias privadas de la app (sin copia de seguridad: allowBackup=false).
 * El password nunca se guarda; el refresh token se descarta al cerrar sesión o si caduca.
 */
class PrefsAlmacenSesion(context: Context) : AlmacenSesion {
  private val prefs = context.applicationContext.getSharedPreferences("regtime_nube", Context.MODE_PRIVATE)

  override fun sesion(): SesionNube? {
    val access = prefs.getString("access", null) ?: return null
    val refresh = prefs.getString("refresh", null) ?: return null
    return SesionNube(
        access, refresh, prefs.getLong("expira", 0), prefs.getString("email", "").orEmpty(), prefs.getString("usuario", "").orEmpty())
  }

  override fun guardarSesion(sesion: SesionNube?) {
    prefs.edit().apply {
      if (sesion == null) {
        listOf("access", "refresh", "expira", "email", "usuario").forEach(::remove)
      } else {
        putString("access", sesion.accessToken)
        putString("refresh", sesion.refreshToken)
        putLong("expira", sesion.expiraEnMs)
        putString("email", sesion.email)
        putString("usuario", sesion.userId)
      }
    }.apply()
  }

  override fun ultimoExitoMs(): Long? = prefs.getLong("ultimo_exito", -1).takeIf { it > 0 }

  override fun ultimoError(): String? = prefs.getString("ultimo_error", null)

  override fun registrarResultado(exitoMs: Long?, error: String?) {
    prefs.edit().apply {
      if (exitoMs != null) putLong("ultimo_exito", exitoMs) else remove("ultimo_exito")
      if (error != null) putString("ultimo_error", error) else remove("ultimo_error")
    }.apply()
  }
}
