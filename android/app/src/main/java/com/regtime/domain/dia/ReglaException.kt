package com.regtime.domain.dia

/** Error de negocio con código estable para el puente (Documentation/06 §2, principio 5). */
class ReglaException(val code: String, message: String) : Exception(message) {
  companion object {
    const val VALIDACION = "E_VALIDACION"
    const val REGLA = "E_REGLA"
    const val NO_ENCONTRADO = "E_NO_ENCONTRADO"
    const val ESTADO_INVALIDO = "E_ESTADO_INVALIDO"
    const val PERMISO = "E_PERMISO"
    const val CANCELADO = "E_CANCELADO"

    fun validacion(msg: String) = ReglaException(VALIDACION, msg)

    fun regla(msg: String) = ReglaException(REGLA, msg)
  }
}
