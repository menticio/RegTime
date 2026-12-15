package com.regtime.platform.foto

import com.regtime.core.id.Uuid7
import com.regtime.domain.foto.MedicionLuz
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CompletableDeferred

/** Une la llamada del puente con la FotoActivity que mide la luz (en el mismo proceso). */
object FotoSolicitudes {
  sealed interface Resultado {
    data class Medida(val medicion: MedicionLuz) : Resultado

    data object Cancelada : Resultado

    data object SinPermiso : Resultado

    data class Fallo(val mensaje: String) : Resultado
  }

  private val pendientes = ConcurrentHashMap<String, CompletableDeferred<Resultado>>()

  fun nueva(): Pair<String, CompletableDeferred<Resultado>> {
    val id = Uuid7.generate(System.currentTimeMillis())
    return id to CompletableDeferred<Resultado>().also { pendientes[id] = it }
  }

  fun completar(id: String, resultado: Resultado) {
    pendientes.remove(id)?.complete(resultado)
  }
}
