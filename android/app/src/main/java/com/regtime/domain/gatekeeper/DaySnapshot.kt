package com.regtime.domain.gatekeeper

import com.regtime.core.time.Deadline
import com.regtime.core.time.Franja
import com.regtime.core.time.TimePoint
import java.time.LocalDate

enum class CategoriaApp {
  ENTRETENIMIENTO,
  NEUTRA,
  TRABAJO,
  APRENDIZAJE,
}

enum class Contexto {
  CASA,
  EMPRESA,
  TRANSITO,
  DESCONOCIDO,
}

enum class EstadoTarea {
  PENDIENTE,
  EN_PROGRESO,
  VERIFICADA,
  PENDIENTE_VALIDACION_TECNICA,
  POSPUESTA,
  VENCIDA,
}

enum class EstadoPaso {
  PENDIENTE,
  COMPLETADO,
  PENDIENTE_VALIDACION_TECNICA,
}

data class PasoRutinaHecho(val id: String, val estado: EstadoPaso)

data class TareaHecho(
    val id: String,
    val estado: EstadoTarea,
    val requeridaParaOcio: Boolean = false,
    val esCritica: Boolean = false,
    /** Epoch ms; null = sin hora límite. */
    val horaLimiteMs: Long? = null,
)

data class Concesion(
    val id: String,
    /** null = toda la categoría ENTRETENIMIENTO. */
    val packageName: String?,
    val hasta: Deadline,
    val revocada: Boolean = false,
)

/** Enfriamiento del Strike 3 o bloqueo extendido del día (RN-04). */
data class Enfriamiento(val hasta: Deadline, val packageInfractor: String)

data class FocusActivo(
    val sesionId: String,
    val appsPermitidas: Set<String>,
    /**
     * El tiempo requerido ya se cumplió y solo falta la nota de cierre. El cronómetro no cuenta, así
     * que la sesión ya no restringe apps (fila 2): si nadie la cierra, no debe bloquear durante días.
     */
    val listaParaCierre: Boolean = false,
)

/**
 * Hechos del día lógico en un instante. Inmutable; lo construye DaySnapshotRepository (ADR-007).
 * Los valores derivados del horario (franja, ventana, minutos a la hora límite) ya vienen
 * calculados por DayClock para que el motor no dependa del perfil.
 */
data class DaySnapshot(
    val ahora: TimePoint,
    val fechaLogica: LocalDate,
    val franja: Franja,
    val dentroVentanaOcio: Boolean,
    val minutosHastaLimiteNoche: Int,
    /** No hubo check-in a tiempo para hoy (RF-05). */
    val modoEstricto: Boolean,
    /** La lista de tareas de hoy existe (a tiempo o registrada después). */
    val listaHoyRegistrada: Boolean,
    /** Ya se hizo el check-in de esta noche para mañana (RN-12). */
    val checkinEstaNocheHecho: Boolean,
    val retosHabilitados: Boolean,
    val contexto: Contexto = Contexto.DESCONOCIDO,
    val pasosRutina: List<PasoRutinaHecho> = emptyList(),
    val tareas: List<TareaHecho> = emptyList(),
    val concesiones: List<Concesion> = emptyList(),
    val enfriamiento: Enfriamiento? = null,
    val focus: FocusActivo? = null,
    /** Paquetes nunca bloqueables: propio, launcher, teclados, marcador, SMS, ajustes, System UI. */
    val listaDura: Set<String> = emptySet(),
    /** Sin entrada = NEUTRA. */
    val categorias: Map<String, CategoriaApp> = emptyMap(),
)
