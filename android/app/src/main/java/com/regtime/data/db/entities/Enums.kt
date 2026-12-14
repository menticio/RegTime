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
