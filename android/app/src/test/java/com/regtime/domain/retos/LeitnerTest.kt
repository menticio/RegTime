package com.regtime.domain.retos

import com.regtime.data.db.entities.RetoInglesEntity
import com.regtime.data.db.entities.SyncMeta
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LeitnerTest {
  private val ahora = 1_000_000_000L

  private fun reto(id: String, caja: Int = 1, proxima: Long? = null) =
      RetoInglesEntity(id, id, "significado $id", caja = caja, proximaPracticaEn = proxima, sync = SyncMeta.new(0))

  @Test
  fun `acertar al primer intento sube de caja hasta la quinta`() {
    val r = Leitner.registrar(reto("a", caja = 2), ResultadoTermino.ACIERTO, ahora)
    assertEquals(3, r.caja)
    assertEquals(ahora + Leitner.INTERVALO_MS[2], r.proximaPracticaEn)
    assertEquals(1, r.aciertos)
    assertEquals(1, r.intentos)
    assertEquals(5, Leitner.registrar(reto("b", caja = 5), ResultadoTermino.ACIERTO, ahora).caja)
  }

  @Test
  fun `acertar con pista mantiene la caja y reprograma`() {
    val r = Leitner.registrar(reto("a", caja = 3), ResultadoTermino.ACIERTO_CON_PISTA, ahora)
    assertEquals(3, r.caja)
    assertEquals(ahora + Leitner.INTERVALO_MS[2], r.proximaPracticaEn)
    assertEquals(1, r.aciertos)
  }

  @Test
  fun `el primer fallo deja el termino vencido y el segundo lo devuelve a la caja 1`() {
    val primero = Leitner.registrar(reto("a", caja = 4), ResultadoTermino.PRIMER_FALLO, ahora)
    assertEquals(4, primero.caja)
    assertEquals(ahora, primero.proximaPracticaEn)
    val segundo = Leitner.registrar(primero, ResultadoTermino.FALLO, ahora)
    assertEquals(1, segundo.caja)
    assertEquals(ahora + Leitner.INTERVALO_MS[0], segundo.proximaPracticaEn)
    assertEquals(0, segundo.aciertos)
    assertEquals(2, segundo.intentos)
  }

  @Test
  fun `elige primero el vencido de caja mas baja y mas atrasado`() {
    val retos =
        listOf(
            reto("nuevo"),
            reto("futuro", caja = 1, proxima = ahora + 1),
            reto("c3", caja = 3, proxima = ahora - 10_000),
            reto("c2-reciente", caja = 2, proxima = ahora - 10),
            reto("c2-viejo", caja = 2, proxima = ahora - 5_000),
        )
    assertEquals("c2-viejo", Leitner.elegir(retos, ahora, emptySet(), Random(1))!!.id)
  }

  @Test
  fun `sin vencidos elige uno nuevo y si no hay, el mas proximo`() {
    val conNuevo = listOf(reto("futuro", proxima = ahora + 5), reto("nuevo"))
    assertEquals("nuevo", Leitner.elegir(conNuevo, ahora, emptySet(), Random(1))!!.id)
    val sinNuevo = listOf(reto("lejos", proxima = ahora + 500), reto("cerca", proxima = ahora + 5))
    assertEquals("cerca", Leitner.elegir(sinNuevo, ahora, emptySet(), Random(1))!!.id)
  }

  @Test
  fun `excluye el termino recien mostrado salvo que sea el unico`() {
    val retos = listOf(reto("a", proxima = ahora - 1), reto("b", proxima = ahora + 1))
    assertEquals("b", Leitner.elegir(retos, ahora, setOf("a"), Random(1))!!.id)
    assertEquals("a", Leitner.elegir(listOf(reto("a")), ahora, setOf("a"), Random(1))!!.id)
    assertNull(Leitner.elegir(emptyList(), ahora, emptySet(), Random(1)))
  }
}
