package com.regtime.data.sync

/** Tabla sincronizable y su clave primaria local. */
data class TablaSync(val nombre: String, val pk: List<String>)

/**
 * Tablas que suben a la nube (ADR-004, 05 §5): todas excepto las zonas (privacidad de ubicación).
 * El orden sigue las dependencias para que la copia remota sea coherente en cada lote.
 */
object TablasSync {
  val TODAS =
      listOf(
          TablaSync("perfiles_horarios", listOf("id")),
          TablaSync("override_perfil", listOf("fecha_logica")),
          TablaSync("apps_clasificadas", listOf("package_name")),
          TablaSync("pasos_rutina", listOf("id")),
          TablaSync("registro_rutina", listOf("id")),
          TablaSync("checkins_nocturnos", listOf("fecha_logica_objetivo")),
          TablaSync("tareas_diarias", listOf("id")),
          TablaSync("sesiones_foco", listOf("id")),
          TablaSync("intervalos_foco", listOf("id")),
          TablaSync("recordatorios_obligacion", listOf("id")),
          TablaSync("concesiones_ocio", listOf("id")),
          TablaSync("retos_ingles", listOf("id")),
          TablaSync("intentos_reto", listOf("id")),
          TablaSync("eventos_strike", listOf("id")),
          TablaSync("eventos_auditoria", listOf("id")),
          TablaSync("resumen_jornada", listOf("fecha_logica")),
      )

  /** Nunca salen del teléfono. */
  val EXCLUIDAS = setOf("zonas_contexto", "zonas_wifi")
}
