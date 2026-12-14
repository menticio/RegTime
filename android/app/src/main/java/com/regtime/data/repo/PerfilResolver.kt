package com.regtime.data.repo

import com.regtime.core.time.DiasSemana
import com.regtime.core.time.Horario
import com.regtime.data.db.entities.PerfilEntity
import java.time.LocalDate
import java.time.LocalTime

/** Perfil efectivo de una fecha (Documentation/04-srs.md, glosario). Función pura. */
object PerfilResolver {

  /**
   * Override del día → perfil cuyo bitmask incluye el día → perfil predeterminado → cualquiera.
   * Si hay varios para el mismo día (no debería: CU-01 lo valida) gana el de nombre menor.
   */
  fun efectivo(perfiles: List<PerfilEntity>, fecha: LocalDate, overridePerfilId: String?): PerfilEntity? {
    val activos = perfiles.filter { it.sync.deletedAt == null }.sortedBy { it.nombre }
    overridePerfilId?.let { id -> activos.firstOrNull { it.id == id }?.let { return it } }
    return activos.firstOrNull { DiasSemana.contiene(it.diasSemana, fecha.dayOfWeek) }
        ?: activos.firstOrNull { it.esPredeterminado }
        ?: activos.firstOrNull()
  }

  fun horario(p: PerfilEntity) =
      Horario(
          horaDespertar = p.horaDespertar,
          horaLimiteNoche = p.horaLimiteNoche,
          jornadaInicio = p.jornadaInicio,
          jornadaFin = p.jornadaFin,
          ocioInicio = p.ventanaOcioInicio,
          ocioFin = p.ventanaOcioFin,
      )

  /** Sin perfiles configurados el día lógico usa este horario neutro (sin restricciones horarias). */
  val HORARIO_POR_DEFECTO = Horario(horaDespertar = LocalTime.of(4, 0), horaLimiteNoche = LocalTime.of(23, 0))
}
