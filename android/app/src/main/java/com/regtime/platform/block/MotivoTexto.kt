package com.regtime.platform.block

import com.regtime.domain.gatekeeper.ReasonCode

/** Texto para el usuario de cada motivo de bloqueo. */
object MotivoTexto {
  fun de(code: ReasonCode): String =
      when (code) {
        ReasonCode.ENFRIAMIENTO -> "Enfriamiento activo por strikes"
        ReasonCode.FOCUS -> "Sesión de foco en curso: esta app no está permitida"
        ReasonCode.HORARIO_DESCANSO -> "Es horario de descanso"
        ReasonCode.CHECKIN_PENDIENTE -> "Modo estricto: registra primero la lista de hoy"
        ReasonCode.RUTINA_PENDIENTE -> "Completa tu rutina matutina"
        ReasonCode.OBLIGACION_VENCIDA -> "Tienes una obligación crítica vencida"
        ReasonCode.FUERA_DE_VENTANA -> "Fuera de tu ventana de ocio"
        ReasonCode.CONTEXTO_LABORAL -> "Estás en la empresa"
        ReasonCode.TAREAS_PENDIENTES -> "Faltan tareas requeridas para el ocio"
        ReasonCode.CHECKIN_REQUERIDO -> "Haz el check-in de esta noche"
        ReasonCode.RETO_REQUERIDO -> "Reto de inglés requerido (disponible en la Fase 4)"
        ReasonCode.LISTA_DURA, ReasonCode.CONCESION_VIGENTE, ReasonCode.SIN_RESTRICCION -> code.name
      }
}
