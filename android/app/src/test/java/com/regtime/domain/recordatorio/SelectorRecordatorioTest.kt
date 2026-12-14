package com.regtime.domain.recordatorio

import com.regtime.core.time.Franja
import com.regtime.data.db.entities.CategoriaTarea
import com.regtime.data.db.entities.SyncMeta
import com.regtime.data.db.entities.TareaEntity
import com.regtime.data.db.entities.TipoValidacion
import com.regtime.domain.gatekeeper.EstadoTarea
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SelectorRecordatorioTest {
  private val min = 60_000L
  private val ahora = 1_000 * min

  private fun t(
      id: String,
      categoria: CategoriaTarea = CategoriaTarea.EMPRESA,
      estado: EstadoTarea = EstadoTarea.PENDIENTE,
      critica: Boolean = false,
      limite: Long? = null,
  ) =
      TareaEntity(
          id = id,
          fechaLogica = LocalDate.of(2026, 12, 14),
          titulo = id,
          categoria = categoria,
          tipoValidacion = TipoValidacion.CONFIRMACION,
          esCritica = critica,
          horaLimite = limite,
          estado = estado,
          sync = SyncMeta.new(0))

  private fun elegir(
      tareas: List<TareaEntity>,
      ultimos: Map<String, Long> = emptyMap(),
      franja: Franja = Franja.JORNADA,
      focus: Boolean = false,
  ) = SelectorRecordatorio.elegir(tareas, ultimos, ahora, franja, intervaloMin = 45, focusActivo = focus)?.id

  @Test
  fun `solo EMPRESA pendientes, en jornada o tarde y sin foco activo`() {
    assertNull(elegir(listOf(t("p", CategoriaTarea.PROYECTO))))
    assertNull(elegir(listOf(t("v", estado = EstadoTarea.VERIFICADA), t("x", estado = EstadoTarea.POSPUESTA))))
    assertNull(elegir(listOf(t("a")), franja = Franja.MANANA))
    assertNull(elegir(listOf(t("a")), focus = true))
    assertEquals("a", elegir(listOf(t("a")), franja = Franja.TARDE_NOCHE))
  }

  @Test
  fun `anti fatiga por tarea y entre avisos`() {
    assertNull(elegir(listOf(t("a"), t("b")), mapOf("a" to ahora - 10 * min)))
    assertEquals("b", elegir(listOf(t("a"), t("b")), mapOf("a" to ahora - 45 * min)))
    assertNull(elegir(listOf(t("a")), mapOf("a" to ahora - 44 * min)))
  }

  @Test
  fun `prioridad - critica vencida, luego hora limite mas cercana`() {
    val tareas =
        listOf(
            t("sin-limite"),
            t("tarde", limite = ahora + 300 * min),
            t("pronto", limite = ahora + 30 * min),
            t("vencida", estado = EstadoTarea.VENCIDA, critica = true, limite = ahora - min))
    assertEquals("vencida", elegir(tareas))
    assertEquals("pronto", elegir(tareas.filter { it.id != "vencida" }))
  }
}
