package com.regtime.domain.gatekeeper

import com.regtime.core.time.Franja

/**
 * Motor de reglas (ADR-005, ADR-007). Función pura: sin Android, sin base de datos, sin reloj.
 * Implementa la tabla canónica de Documentation/flujo_estado/precedencia-reglas.md.
 */
object GatekeeperEngine {

  /** RN-12: minutos antes de la hora límite desde los que el ocio exige el check-in de la noche. */
  const val MINUTOS_CHECKIN_REQUERIDO = 45

  /** RN-09: validaciones técnicas pendientes que cuentan como cumplidas por día lógico. */
  const val CUPO_VALIDACION_TECNICA = 1

  fun evaluar(s: DaySnapshot, packageName: String): Decision {
    // Fila 0
    if (packageName in s.listaDura) return Decision(Accion.PERMITIR, ReasonCode.LISTA_DURA)

    val categoria = s.categorias[packageName] ?: CategoriaApp.NEUTRA
    val esOcio = categoria == CategoriaApp.ENTRETENIMIENTO
    val focusViolado = focusViolado(s, packageName, categoria)

    val motivos = ArrayList<ReasonCode>()
    var bloqueadoHasta: Long? = null

    // Fila 1
    val enfriamiento = s.enfriamiento
    if (enfriamiento != null &&
        enfriamiento.hasta.isActiveAt(s.ahora) &&
        (esOcio || packageName == enfriamiento.packageInfractor)) {
      motivos += ReasonCode.ENFRIAMIENTO
      bloqueadoHasta = enfriamiento.hasta.wallMs
    }
    // Fila 2
    if (focusViolado) motivos += ReasonCode.FOCUS

    if (!esOcio) {
      if (motivos.isEmpty()) return Decision(Accion.PERMITIR, ReasonCode.SIN_RESTRICCION)
      return bloqueo(motivos, focusViolado, bloqueadoHasta)
    }

    // Filas 3–10 (solo ENTRETENIMIENTO)
    val restricciones = restriccionesDeOcio(s)
    motivos += restricciones.motivos
    if (motivos.isNotEmpty()) {
      return bloqueo(
          motivos,
          focusViolado,
          bloqueadoHasta,
          restricciones.tareas,
          concesionesVigentes(s, packageName).map { it.id })
    }

    // Fila 11
    if (concesionesVigentes(s, packageName).isNotEmpty()) {
      return Decision(Accion.PERMITIR, ReasonCode.CONCESION_VIGENTE)
    }
    // Fila 12
    if (s.retosHabilitados) return Decision(Accion.PEDIR_RETO, ReasonCode.RETO_REQUERIDO)
    // Fila 13
    return Decision(Accion.PERMITIR_CON_CONCESION_DIRECTA, ReasonCode.SIN_RESTRICCION)
  }

  fun faseDelDia(s: DaySnapshot): FaseDia =
      when {
        s.modoEstricto && !s.listaHoyRegistrada -> FaseDia.CHECKIN_PENDIENTE_ESTRICTO
        // La validación técnica pendiente no frena la fase productiva, solo el ocio.
        s.pasosRutina.any { it.estado == EstadoPaso.PENDIENTE } -> FaseDia.RUTINA_PENDIENTE
        restriccionesDeOcio(s).motivos.isEmpty() -> FaseDia.OCIO_DISPONIBLE
        else -> FaseDia.PRODUCTIVA
      }

  /** Motivos de las filas 3–10 que hoy impiden el ocio, independientes de la app. */
  fun motivosSinOcio(s: DaySnapshot): List<ReasonCode> = restriccionesDeOcio(s).motivos

  private class Restricciones(val motivos: List<ReasonCode>, val tareas: List<String>)

  private fun restriccionesDeOcio(s: DaySnapshot): Restricciones {
    val motivos = ArrayList<ReasonCode>()
    val tareas = LinkedHashSet<String>()
    val tecnicasAceptadas = tecnicasAceptadas(s)

    // Fila 3
    if (s.franja == Franja.DESCANSO) motivos += ReasonCode.HORARIO_DESCANSO
    // Fila 4
    if (s.modoEstricto && !s.listaHoyRegistrada) motivos += ReasonCode.CHECKIN_PENDIENTE
    // Fila 5
    if (s.pasosRutina.any { !cumplido(it.id, it.estado == EstadoPaso.COMPLETADO, it.estado, tecnicasAceptadas) }) {
      motivos += ReasonCode.RUTINA_PENDIENTE
    }
    // Fila 6: crítica con hora límite superada y sin verificar (VENCIDA se evalúa al leer).
    val vencidas =
        s.tareas.filter {
          it.esCritica &&
              it.estado != EstadoTarea.VERIFICADA &&
              (it.estado == EstadoTarea.VENCIDA || (it.horaLimiteMs != null && s.ahora.wallMs >= it.horaLimiteMs))
        }
    if (vencidas.isNotEmpty()) {
      motivos += ReasonCode.OBLIGACION_VENCIDA
      vencidas.forEach { tareas += it.id }
    }
    // Fila 7: en modo estricto tampoco hay ocio antes de TARDE_NOCHE.
    val antesDeTarde = s.franja == Franja.MANANA || s.franja == Franja.JORNADA
    if (!s.dentroVentanaOcio || (s.modoEstricto && antesDeTarde)) motivos += ReasonCode.FUERA_DE_VENTANA
    // Fila 8
    if (s.contexto == Contexto.EMPRESA) motivos += ReasonCode.CONTEXTO_LABORAL
    // Fila 9
    val requeridas =
        s.tareas.filter {
          it.requeridaParaOcio &&
              !cumplido(it.id, it.estado == EstadoTarea.VERIFICADA, tareaATecnica(it.estado), tecnicasAceptadas)
        }
    if (requeridas.isNotEmpty()) {
      motivos += ReasonCode.TAREAS_PENDIENTES
      requeridas.forEach { tareas += it.id }
    }
    // Fila 10
    if (s.franja != Franja.DESCANSO &&
        s.minutosHastaLimiteNoche <= MINUTOS_CHECKIN_REQUERIDO &&
        !s.checkinEstaNocheHecho) {
      motivos += ReasonCode.CHECKIN_REQUERIDO
    }
    return Restricciones(motivos, tareas.toList())
  }

  private fun focusViolado(s: DaySnapshot, packageName: String, categoria: CategoriaApp): Boolean {
    val focus = s.focus ?: return false
    if (focus.listaParaCierre) return false
    return categoria != CategoriaApp.TRABAJO && packageName !in focus.appsPermitidas
  }

  private fun concesionesVigentes(s: DaySnapshot, packageName: String): List<Concesion> =
      s.concesiones.filter {
        !it.revocada && (it.packageName == null || it.packageName == packageName) && it.hasta.isActiveAt(s.ahora)
      }

  private fun bloqueo(
      motivos: List<ReasonCode>,
      focusViolado: Boolean,
      bloqueadoHasta: Long?,
      tareas: List<String> = emptyList(),
      revocar: List<String> = emptyList(),
  ) =
      Decision(
          accion = if (focusViolado) Accion.PAUSAR_FOCUS_Y_BLOQUEAR else Accion.BLOQUEAR,
          motivo = motivos.first(),
          motivos = motivos,
          bloqueadoHastaMs = bloqueadoHasta,
          tareasPendientes = tareas,
          concesionesARevocar = revocar,
      )

  /**
   * RN-09: solo las primeras [CUPO_VALIDACION_TECNICA] validaciones técnicas del día cuentan como
   * cumplidas (primero los pasos de rutina, luego las tareas, en el orden recibido). Una entidad
   * llega a PENDIENTE_VALIDACION_TECNICA solo después de completar su alternativa.
   */
  private fun tecnicasAceptadas(s: DaySnapshot): Set<String> =
      (s.pasosRutina.filter { it.estado == EstadoPaso.PENDIENTE_VALIDACION_TECNICA }.map { it.id } +
              s.tareas.filter { it.estado == EstadoTarea.PENDIENTE_VALIDACION_TECNICA }.map { it.id })
          .take(CUPO_VALIDACION_TECNICA)
          .toSet()

  private fun tareaATecnica(e: EstadoTarea): EstadoPaso? =
      if (e == EstadoTarea.PENDIENTE_VALIDACION_TECNICA) EstadoPaso.PENDIENTE_VALIDACION_TECNICA else null

  private fun cumplido(id: String, completado: Boolean, estado: EstadoPaso?, aceptadas: Set<String>) =
      completado || (estado == EstadoPaso.PENDIENTE_VALIDACION_TECNICA && id in aceptadas)
}
