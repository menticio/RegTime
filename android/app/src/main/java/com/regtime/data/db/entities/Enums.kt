package com.regtime.data.db.entities

// Enums de persistencia que el motor de reglas no necesita. Room los guarda por nombre (TEXT).
// Los enums que también usa el Gatekeeper viven en com.regtime.domain.gatekeeper.

enum class RigorFocus { PAUSAR, REINICIAR }

enum class TipoContextoZona { CASA, EMPRESA }

enum class CategoriaTarea { EMPRESA, PROYECTO, HABITO }

enum class TipoValidacion { FOCUS_TIMER, FOTO, UBICACION, CONFIRMACION }

enum class TipoValidacionPaso { TEMPORIZADOR, FOTO, CONFIRMACION }

enum class OrigenTarea { CHECKIN_NOCTURNO, AD_HOC }

enum class OrigenConcesion { RETO, DIRECTA }

enum class ModalidadReto { SELECCION, ESCRITURA, VOZ }

/** RN-04: enfriamiento del strike 3 o bloqueo hasta el fin del día lógico (ciclo ≥ 2). */
enum class AlcanceBloqueo { ENFRIAMIENTO, EXTENDIDO_DIA }

enum class TipoEvento {
  TAREA,
  SESION_FOCO,
  RUTINA,
  CONTEXTO,
  STRIKE,
  CONCESION,
  PERFIL,
  PERMISO,
  MANIPULACION,
  RELOJ,
  BLOQUEO,
}

enum class EstadoSesion {
  ACTIVA,
  PAUSADA_POR_APP,
  LISTA_PARA_CIERRE,
  COMPLETADA,
  CANCELADA,
  ABANDONADA;

  /** Sesión viva: como máximo una a la vez (uq_sesion_viva en el DDL). */
  val viva: Boolean
    get() = this == ACTIVA || this == PAUSADA_POR_APP || this == LISTA_PARA_CIERRE
}

enum class MotivoCierreIntervalo { APP_PROHIBIDA, PAUSA_USUARIO, CIERRE, CANCELACION, REINICIO_PROCESO, REINICIO_RIGOR }

enum class RespuestaRecordatorio { SI, AUN_NO, POSPONER, IGNORADO }
