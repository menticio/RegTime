package com.regtime.domain.retos

import com.regtime.data.db.entities.ModalidadReto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EvaluadorRetoTest {

  @Test
  fun `normaliza mayusculas, tildes, apostrofos y guiones`() {
    assertEquals("follow up", EvaluadorReto.normalizar("  Follow-Up! "))
    assertEquals("cafe", EvaluadorReto.normalizar("Café"))
    assertEquals("dont", EvaluadorReto.normalizar("Don’t"))
    assertEquals("trade off", EvaluadorReto.normalizar("trade-off"))
  }

  @Test
  fun `levenshtein cuenta inserciones, borrados y sustituciones`() {
    assertEquals(0, EvaluadorReto.levenshtein("deadline", "deadline"))
    assertEquals(1, EvaluadorReto.levenshtein("deadline", "dedline"))
    assertEquals(1, EvaluadorReto.levenshtein("deadline", "deadlina"))
    assertEquals(2, EvaluadorReto.levenshtein("deadline", "dadlina"))
    assertEquals(3, EvaluadorReto.levenshtein("", "bug"))
  }

  @Test
  fun `escritura tolera un caracter en terminos de cuatro letras o mas`() {
    assertTrue(EvaluadorReto.evaluar(ModalidadReto.ESCRITURA, "deadline", "Deadline"))
    assertTrue(EvaluadorReto.evaluar(ModalidadReto.ESCRITURA, "deadline", "dedline"))
    assertFalse(EvaluadorReto.evaluar(ModalidadReto.ESCRITURA, "deadline", "dedlin"))
    assertTrue(EvaluadorReto.evaluar(ModalidadReto.ESCRITURA, "follow up", "follow-up"))
  }

  @Test
  fun `escritura exige el termino exacto si es corto`() {
    assertTrue(EvaluadorReto.evaluar(ModalidadReto.ESCRITURA, "bug", "BUG"))
    assertFalse(EvaluadorReto.evaluar(ModalidadReto.ESCRITURA, "bug", "bag"))
  }

  @Test
  fun `seleccion no tolera errores`() {
    assertTrue(EvaluadorReto.evaluar(ModalidadReto.SELECCION, "budget", "Budget"))
    assertFalse(EvaluadorReto.evaluar(ModalidadReto.SELECCION, "budget", "budgte"))
  }

  @Test
  fun `voz acepta cualquier alternativa que coincida o contenga el termino`() {
    assertTrue(EvaluadorReto.evaluar(ModalidadReto.VOZ, "deadline", "dead lion\nthe deadline"))
    assertTrue(EvaluadorReto.evaluar(ModalidadReto.VOZ, "follow up", "I will follow up tomorrow"))
    assertFalse(EvaluadorReto.evaluar(ModalidadReto.VOZ, "bug", "debugger"))
    assertFalse(EvaluadorReto.evaluar(ModalidadReto.VOZ, "meeting", "eating\nmeat"))
  }

  @Test
  fun `la pista da la inicial y la longitud sin revelar el termino`() {
    assertEquals("Empieza por «d» (8 letras)", EvaluadorReto.pista("deadline"))
    assertEquals("Empieza por «f» (2 palabras, 8 letras)", EvaluadorReto.pista("Follow up"))
  }

  @Test
  fun `el ejemplo oculta el termino y sus flexiones`() {
    assertEquals("The ____ for the report is Friday.", EvaluadorReto.enmascarar("The deadline for the report is Friday.", "deadline"))
    assertEquals("We ____ every Monday.", EvaluadorReto.enmascarar("We deploy every Monday.", "deploy"))
    assertEquals("Costs ____ this year.", EvaluadorReto.enmascarar("Costs decreased this year.", "decrease"))
    assertEquals("I will ____ with the client.", EvaluadorReto.enmascarar("I will Follow up with the client.", "follow up"))
    // No oculta palabras que solo contienen el término.
    assertEquals("Use the debugger.", EvaluadorReto.enmascarar("Use the debugger.", "bug"))
  }
}
