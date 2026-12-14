package com.regtime.data.repo

import com.regtime.core.time.DiasSemana
import com.regtime.data.db.entities.PerfilEntity
import com.regtime.data.db.entities.SyncMeta
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PerfilResolverTest {
  private fun perfil(id: String, dias: Int, predeterminado: Boolean = false, borrado: Boolean = false) =
      PerfilEntity(
          id = id,
          nombre = id,
          diasSemana = dias,
          esPredeterminado = predeterminado,
          horaDespertar = LocalTime.of(4, 0),
          horaLimiteNoche = LocalTime.of(23, 0),
          sync = SyncMeta.new(0).copy(deletedAt = if (borrado) 1 else null),
      )

  private val laboral = perfil("laboral", 31)
  private val finde = perfil("finde", 96, predeterminado = true)
  private val lunes = LocalDate.of(2026, 12, 14)
  private val sabado = LocalDate.of(2026, 12, 19)

  @Test
  fun `elige por dia de la semana`() {
    assertEquals("laboral", PerfilResolver.efectivo(listOf(laboral, finde), lunes, null)?.id)
    assertEquals("finde", PerfilResolver.efectivo(listOf(laboral, finde), sabado, null)?.id)
  }

  @Test
  fun `el override del dia gana`() {
    assertEquals("finde", PerfilResolver.efectivo(listOf(laboral, finde), lunes, "finde")?.id)
  }

  @Test
  fun `sin perfil para el dia usa el predeterminado y luego cualquiera`() {
    val soloLaboral = listOf(laboral, perfil("libre", 0, predeterminado = true))
    assertEquals("libre", PerfilResolver.efectivo(soloLaboral, sabado, null)?.id)
    assertEquals("laboral", PerfilResolver.efectivo(listOf(laboral), sabado, null)?.id)
  }

  @Test
  fun `ignora borrados y sin perfiles devuelve null`() {
    assertEquals("finde", PerfilResolver.efectivo(listOf(perfil("x", DiasSemana.TODOS, borrado = true), finde), lunes, null)?.id)
    assertNull(PerfilResolver.efectivo(emptyList(), lunes, null))
  }
}
