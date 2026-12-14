package com.regtime.domain.gatekeeper

/** Filas de Documentation/flujo_estado/precedencia-reglas.md, en orden. */
enum class ReasonCode {
  LISTA_DURA,
  ENFRIAMIENTO,
  FOCUS,
  HORARIO_DESCANSO,
  CHECKIN_PENDIENTE,
  RUTINA_PENDIENTE,
  OBLIGACION_VENCIDA,
  FUERA_DE_VENTANA,
  CONTEXTO_LABORAL,
  TAREAS_PENDIENTES,
  CHECKIN_REQUERIDO,
  CONCESION_VIGENTE,
  RETO_REQUERIDO,
  SIN_RESTRICCION,
}

enum class Accion {
  PERMITIR,
  /** Fila 13: permitir y crear una concesión DIRECTA. */
  PERMITIR_CON_CONCESION_DIRECTA,
  BLOQUEAR,
  PAUSAR_FOCUS_Y_BLOQUEAR,
  PEDIR_RETO,
}

enum class FaseDia {
  CHECKIN_PENDIENTE_ESTRICTO,
  RUTINA_PENDIENTE,
  PRODUCTIVA,
  OCIO_DISPONIBLE,
}

data class Decision(
    val accion: Accion,
    /** Fila que decidió. */
    val motivo: ReasonCode,
    /** Todas las filas 1–10 incumplidas, en orden, para la pantalla de bloqueo. */
    val motivos: List<ReasonCode> = listOf(motivo),
    /** Epoch ms hasta el que dura el bloqueo, si se conoce (enfriamiento). */
    val bloqueadoHastaMs: Long? = null,
    /** Tareas que impiden el ocio (filas 6 y 9). */
    val tareasPendientes: List<String> = emptyList(),
    /** Concesiones vigentes que una regla de mayor prioridad anula. */
    val concesionesARevocar: List<String> = emptyList(),
)
