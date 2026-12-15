package com.regtime.domain.retos

import com.regtime.data.db.entities.ModalidadReto
import java.text.Normalizer
import java.util.Locale

/** CU-08 paso 3: la respuesta la evalúa Kotlin (A-11). Funciones puras. */
object EvaluadorReto {

  /** Términos con menos letras exigen coincidencia exacta: con 1 error "bug" aceptaría "bag". */
  const val MIN_LETRAS_TOLERANCIA = 4

  private val MARCAS = Regex("\\p{M}+")
  private val APOSTROFOS = Regex("['’]")
  private val SEPARADORES = Regex("[^a-z0-9]+")

  /** Minúsculas, sin tildes ni apóstrofos; guiones y signos pasan a un espacio. */
  fun normalizar(texto: String): String =
      Normalizer.normalize(texto.lowercase(Locale.ROOT), Normalizer.Form.NFD)
          .replace(MARCAS, "")
          .replace(APOSTROFOS, "")
          .replace(SEPARADORES, " ")
          .trim()

  fun levenshtein(a: String, b: String): Int {
    var previa = IntArray(b.length + 1) { it }
    for (i in 1..a.length) {
      val actual = IntArray(b.length + 1)
      actual[0] = i
      for (j in 1..b.length) {
        val costo = if (a[i - 1] == b[j - 1]) 0 else 1
        actual[j] = minOf(previa[j] + 1, actual[j - 1] + 1, previa[j - 1] + costo)
      }
      previa = actual
    }
    return previa[b.length]
  }

  /**
   * SELECCION: la opción elegida debe ser el término. ESCRITURA: Levenshtein ≤ 1 (términos de 4+
   * letras). VOZ: [respuesta] trae las alternativas de la transcripción separadas por saltos de
   * línea; basta una que coincida o que contenga el término como palabras completas.
   */
  fun evaluar(modalidad: ModalidadReto, termino: String, respuesta: String): Boolean {
    val t = normalizar(termino)
    if (t.isEmpty()) return false
    return when (modalidad) {
      ModalidadReto.SELECCION -> normalizar(respuesta) == t
      ModalidadReto.ESCRITURA -> cercano(normalizar(respuesta), t)
      ModalidadReto.VOZ ->
          respuesta.split('\n').map(::normalizar).any { cercano(it, t) || " $it ".contains(" $t ") }
    }
  }

  private fun cercano(respuesta: String, termino: String): Boolean =
      respuesta == termino ||
          (termino.count { it != ' ' } >= MIN_LETRAS_TOLERANCIA && levenshtein(respuesta, termino) <= 1)

  /** Pista tras el primer fallo (FA-02): inicial y longitud, sin revelar el término. */
  fun pista(termino: String): String {
    val palabras = termino.trim().split(Regex("\\s+"))
    val letras = termino.count { it.isLetterOrDigit() }
    val forma = if (palabras.size > 1) "${palabras.size} palabras, $letras letras" else "$letras letras"
    return "Empieza por «${termino.trim().first().lowercaseChar()}» ($forma)"
  }

  /** Oculta el término (y sus flexiones simples) en el ejemplo para no regalar la respuesta. */
  fun enmascarar(ejemplo: String, termino: String): String =
      Regex("(?i)(?<![\\p{L}\\d])" + Regex.escape(termino.trim()) + "(s|es|ed|d|ing)?(?![\\p{L}\\d])")
          .replace(ejemplo, "____")
}
