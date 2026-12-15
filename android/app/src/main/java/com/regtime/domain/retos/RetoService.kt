package com.regtime.domain.retos

import androidx.room.withTransaction
import com.regtime.core.id.Uuid7
import com.regtime.data.db.AppDatabase
import com.regtime.data.db.entities.IntentoRetoEntity
import com.regtime.data.db.entities.ModalidadReto
import com.regtime.data.db.entities.OrigenConcesion
import com.regtime.data.db.entities.RetoInglesEntity
import com.regtime.data.db.entities.SyncMeta
import com.regtime.data.repo.DaySnapshotRepository
import com.regtime.domain.access.Concesiones
import com.regtime.domain.dia.ReglaException
import com.regtime.domain.gatekeeper.Accion
import com.regtime.domain.gatekeeper.GatekeeperEngine
import kotlin.random.Random
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Término del banco semilla (assets). */
data class TerminoSemilla(val termino: String, val significado: String, val ejemplo: String?)

/** Lo que ve la UI: nunca incluye la respuesta (salvo como una de las opciones en SELECCION). */
data class RetoVista(
    val retoId: String,
    val modalidad: ModalidadReto,
    val significado: String,
    /** Ejemplo con el término oculto; null si el término no tiene ejemplo. */
    val ejemplo: String?,
    /** Solo SELECCION: el término y tres distractores, en orden aleatorio. */
    val opciones: List<String>,
    /** null = práctica: acertar no crea concesión. */
    val paquete: String?,
    /** 1 o 2 (FA-02: el segundo intento llega con pista). */
    val intento: Int,
    val pista: String?,
)

data class ResultadoReto(
    val aprobado: Boolean,
    /** Tras el segundo fallo: la respuesta correcta. */
    val correcta: String? = null,
    /** Tras el primer fallo. */
    val pista: String? = null,
    /** Tras el segundo fallo: un reto nuevo en SELECCION (siempre resoluble, sin bucle). */
    val siguiente: RetoVista? = null,
    val concesionHastaMs: Long? = null,
    /** Se pidió una app y no se creó concesión: motivo del Gatekeeper en ese momento. */
    val sinConcesion: String? = null,
)

data class ProgresoRetos(
    /** Términos por caja: índice 0 = caja 1. */
    val porCaja: List<Int>,
    val total: Int,
    val aciertosHoy: Int,
)

/**
 * CU-08 y RN-10. Kotlin elige el término (Leitner), evalúa la respuesta y crea la concesión: la UI
 * solo presenta (A-11). El reto en curso vive en memoria; si el proceso muere se pide otro.
 */
class RetoService(
    private val db: AppDatabase,
    private val repo: DaySnapshotRepository,
    private val semilla: suspend () -> List<TerminoSemilla>,
    private val vozDisponible: suspend () -> Boolean,
    private val random: Random = Random.Default,
) {
  companion object {
    const val OPCIONES = 4
  }

  private class EnCurso(
      val reto: RetoInglesEntity,
      val modalidad: ModalidadReto,
      val paquete: String?,
      val opciones: List<String>,
      var fallos: Int = 0,
  )

  private val mutex = Mutex()
  private var actual: EnCurso? = null

  /** Fusiona la semilla por término: los ya existentes conservan su progreso. Devuelve el total. */
  suspend fun importarSemilla(): Int {
    val terminos = semilla().filter { it.termino.isNotBlank() && it.significado.isNotBlank() }
    if (terminos.isNotEmpty()) {
      val ahora = repo.resolverDia().ahora.wallMs
      db.retos()
          .insertarSemilla(
              terminos.map {
                RetoInglesEntity(
                    id = Uuid7.generate(ahora),
                    termino = it.termino.trim(),
                    significado = it.significado.trim(),
                    ejemplo = it.ejemplo?.trim()?.takeIf(String::isNotEmpty),
                    sync = SyncMeta.new(ahora),
                )
              })
    }
    return db.retos().total()
  }

  /**
   * [paquete] = app de ocio que se quiere abrir (null = práctica). [modalidad] null = la preferida
   * del término. Cambiar solo la modalidad conserva el término y sus fallos (FA-01); cualquier otra
   * petición trae un término distinto.
   */
  suspend fun solicitar(paquete: String?, modalidad: ModalidadReto?): RetoVista =
      mutex.withLock {
        if (db.retos().total() == 0) importarSemilla()
        val retos = db.retos().activos()
        if (retos.isEmpty()) throw ReglaException.regla("El banco de términos está vacío")
        val previo = actual
        if (previo != null && previo.paquete == paquete && modalidad != null && modalidad != previo.modalidad) {
          val reto = db.retos().porId(previo.reto.id) ?: previo.reto
          return@withLock iniciar(reto, resolverModalidad(modalidad, explicita = true), paquete, retos, previo.fallos)
        }
        val ahora = repo.resolverDia().ahora.wallMs
        val reto = checkNotNull(Leitner.elegir(retos, ahora, setOfNotNull(previo?.reto?.id), random))
        iniciar(reto, resolverModalidad(modalidad ?: reto.modalidadPreferida, explicita = modalidad != null), paquete, retos)
      }

  suspend fun responder(retoId: String, respuesta: String, modalidad: ModalidadReto): ResultadoReto =
      mutex.withLock {
        val enCurso =
            actual?.takeIf { it.reto.id == retoId }
                ?: throw ReglaException(ReglaException.ESTADO_INVALIDO, "Ese reto ya no está vigente: pide uno nuevo")
        if (modalidad != enCurso.modalidad) {
          throw ReglaException(ReglaException.ESTADO_INVALIDO, "La modalidad no coincide con el reto en curso")
        }
        if (respuesta.isBlank()) throw ReglaException.validacion("Escribe una respuesta")
        if (modalidad == ModalidadReto.SELECCION &&
            enCurso.opciones.none { EvaluadorReto.normalizar(it) == EvaluadorReto.normalizar(respuesta) }) {
          throw ReglaException.validacion("Elige una de las opciones")
        }

        val aprobado = EvaluadorReto.evaluar(modalidad, enCurso.reto.termino, respuesta)
        val snapshot = repo.snapshot()
        val ahora = snapshot.ahora
        val reto = db.retos().porId(enCurso.reto.id) ?: enCurso.reto
        val normalizada = respuestaNormalizada(modalidad, enCurso.reto.termino, respuesta)

        if (aprobado) {
          // RN-10: solo hay concesión si en este momento el Gatekeeper pediría el reto para esa app.
          val decision = enCurso.paquete?.let { GatekeeperEngine.evaluar(snapshot, it) }
          val concede = decision?.accion == Accion.PEDIR_RETO
          val resultado = if (enCurso.fallos == 0) ResultadoTermino.ACIERTO else ResultadoTermino.ACIERTO_CON_PISTA
          val concesion =
              db.withTransaction {
                val c =
                    if (concede) {
                      val dia = repo.resolverDia(ahora)
                      Concesiones.crear(
                          db, repo, ahora, snapshot.fechaLogica, dia.perfil.duracionConcesionMin, OrigenConcesion.RETO, enCurso.paquete)
                    } else null
                registrarIntento(reto, modalidad, normalizada, true, enCurso.paquete, c?.id, ahora.wallMs)
                db.retos().upsert(Leitner.registrar(reto, resultado, ahora.wallMs))
                c
              }
          actual = null
          return@withLock ResultadoReto(
              aprobado = true,
              concesionHastaMs = concesion?.hasta,
              sinConcesion = if (decision != null && !concede) decision.motivo.name else null)
        }

        if (enCurso.fallos == 0) {
          db.withTransaction {
            registrarIntento(reto, modalidad, normalizada, false, enCurso.paquete, null, ahora.wallMs)
            db.retos().upsert(Leitner.registrar(reto, ResultadoTermino.PRIMER_FALLO, ahora.wallMs))
          }
          enCurso.fallos = 1
          return@withLock ResultadoReto(aprobado = false, pista = EvaluadorReto.pista(reto.termino))
        }

        // FA-02: segundo fallo → se muestra la respuesta y llega un reto nuevo en SELECCION.
        db.withTransaction {
          registrarIntento(reto, modalidad, normalizada, false, enCurso.paquete, null, ahora.wallMs)
          db.retos().upsert(Leitner.registrar(reto, ResultadoTermino.FALLO, ahora.wallMs))
        }
        val retos = db.retos().activos()
        val nuevo = checkNotNull(Leitner.elegir(retos, ahora.wallMs, setOf(reto.id), random))
        val siguiente = iniciar(nuevo, ModalidadReto.SELECCION, enCurso.paquete, retos)
        ResultadoReto(aprobado = false, correcta = reto.termino, siguiente = siguiente)
      }

  suspend fun progreso(): ProgresoRetos {
    val porCaja = db.retos().porCaja().associate { it.caja to it.cantidad }
    val dia = repo.resolverDia()
    // El día lógico empieza a la hora de despertar del perfil efectivo (RN-07).
    val inicioDia = dia.fecha.atTime(dia.perfil.horaDespertar).atZone(dia.ahora.zone).toInstant().toEpochMilli()
    return ProgresoRetos(
        porCaja = (1..Leitner.CAJAS).map { porCaja[it] ?: 0 },
        total = porCaja.values.sum(),
        aciertosHoy = db.retos().aciertosDesde(inicioDia),
    )
  }

  private suspend fun resolverModalidad(m: ModalidadReto, explicita: Boolean): ModalidadReto {
    if (m != ModalidadReto.VOZ || vozDisponible()) return m
    // FA-01: sin reconocimiento de voz sin conexión la modalidad VOZ no existe.
    if (explicita) throw ReglaException.regla("Este teléfono no tiene reconocimiento de voz en inglés sin conexión")
    return ModalidadReto.ESCRITURA
  }

  private fun iniciar(
      reto: RetoInglesEntity,
      modalidad: ModalidadReto,
      paquete: String?,
      banco: List<RetoInglesEntity>,
      fallos: Int = 0,
  ): RetoVista {
    val opciones =
        if (modalidad == ModalidadReto.SELECCION) {
          val propio = EvaluadorReto.normalizar(reto.termino)
          val distractores =
              banco
                  .map { it.termino }
                  .filter { EvaluadorReto.normalizar(it) != propio }
                  .distinctBy(EvaluadorReto::normalizar)
                  .shuffled(random)
                  .take(OPCIONES - 1)
          (distractores + reto.termino).shuffled(random)
        } else emptyList()
    actual = EnCurso(reto, modalidad, paquete, opciones, fallos)
    return RetoVista(
        retoId = reto.id,
        modalidad = modalidad,
        significado = reto.significado,
        ejemplo = reto.ejemplo?.let { EvaluadorReto.enmascarar(it, reto.termino) },
        opciones = opciones,
        paquete = paquete,
        intento = fallos + 1,
        pista = if (fallos > 0) EvaluadorReto.pista(reto.termino) else null,
    )
  }

  /** En VOZ se guarda la alternativa que coincidió (o la primera), no todas. */
  private fun respuestaNormalizada(modalidad: ModalidadReto, termino: String, respuesta: String): String {
    if (modalidad != ModalidadReto.VOZ) return EvaluadorReto.normalizar(respuesta)
    val alternativas = respuesta.split('\n').filter(String::isNotBlank)
    val acierto = alternativas.firstOrNull { EvaluadorReto.evaluar(ModalidadReto.VOZ, termino, it) }
    return EvaluadorReto.normalizar(acierto ?: alternativas.firstOrNull().orEmpty())
  }

  private suspend fun registrarIntento(
      reto: RetoInglesEntity,
      modalidad: ModalidadReto,
      normalizada: String,
      aprobado: Boolean,
      paquete: String?,
      concesionId: String?,
      ahoraMs: Long,
  ) =
      db.retos()
          .insertarIntento(
              IntentoRetoEntity(
                  id = Uuid7.generate(ahoraMs),
                  retoId = reto.id,
                  ocurridoEn = ahoraMs,
                  modalidad = modalidad,
                  respuestaNormalizada = normalizada,
                  aprobado = aprobado,
                  packageSolicitado = paquete,
                  concesionId = concesionId,
                  sync = SyncMeta.new(ahoraMs),
              ))
}
