package com.regtime.domain.dia

import com.regtime.domain.gatekeeper.EstadoTarea
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Reglas puras de hora límite de las tareas (focus-timer.md §1, CU-06 FA-02). */
object Vencimiento {

  /** Estados que pasan a VENCIDA al superar la hora límite. EN_PROGRESO no: hay una sesión viva. */
  private val VENCIBLES = setOf(EstadoTarea.PENDIENTE, EstadoTarea.POSPUESTA)

  fun vence(estado: EstadoTarea, horaLimiteMs: Long?, ahoraMs: Long): Boolean =
      estado in VENCIBLES && horaLimiteMs != null && ahoraMs >= horaLimiteMs

  /**
   * Instante de una hora dentro del día lógico [fecha]: las horas anteriores al despertar caen en la
   * madrugada del día calendario siguiente (RN-07).
   */
  fun instante(fecha: LocalDate, hora: LocalTime, horaDespertar: LocalTime, zona: ZoneId): Long {
    val dia = if (hora < horaDespertar) fecha.plusDays(1) else fecha
    return dia.atTime(hora).atZone(zona).toInstant().toEpochMilli()
  }
}
