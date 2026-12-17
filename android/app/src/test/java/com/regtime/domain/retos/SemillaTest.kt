package com.regtime.domain.retos

import com.regtime.data.db.entities.ModalidadReto
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Valida el banco semilla real de assets (Robolectric aporta org.json). */
@RunWith(RobolectricTestRunner::class)
class SemillaTest {
  private val terminos = Semilla.parse(File("src/main/assets/${Semilla.RUTA}").readText())

  @Test
  fun `el banco tiene unos 300 terminos sin repetir`() {
    assertTrue("solo ${terminos.size}", terminos.size >= 300)
    val normalizados = terminos.map { EvaluadorReto.normalizar(it.termino) }
    assertEquals(normalizados.size, normalizados.toSet().size)
  }

  @Test
  fun `incluye el banco B2 y el resto queda en B1`() {
    val porNivel = terminos.groupingBy { it.nivel }.eachCount()
    assertTrue("B2: ${porNivel["B2"]}", (porNivel["B2"] ?: 0) >= 500)
    assertEquals(setOf("B1", "B2"), porNivel.keys)
  }

  @Test
  fun `cada termino tiene significado unico y un ejemplo que lo oculta`() {
    terminos.forEach {
      assertTrue(it.termino, it.significado.isNotBlank())
      val ejemplo = checkNotNull(it.ejemplo) { it.termino }
      val oculto = EvaluadorReto.enmascarar(ejemplo, it.termino)
      assertTrue("el ejemplo de «${it.termino}» no lo oculta", oculto.contains("____"))
      assertTrue(EvaluadorReto.evaluar(ModalidadReto.ESCRITURA, it.termino, it.termino))
    }
    assertEquals(terminos.size, terminos.map { it.significado }.toSet().size)
  }
}
