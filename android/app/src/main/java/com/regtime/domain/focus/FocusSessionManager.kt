package com.regtime.domain.focus

import androidx.room.withTransaction
import com.regtime.core.id.Uuid7
import com.regtime.core.time.Clock
import com.regtime.core.time.TimePoint
import com.regtime.data.db.AppDatabase
import com.regtime.data.db.entities.EstadoSesion
import com.regtime.data.db.entities.IntervaloFocoEntity
import com.regtime.data.db.entities.MotivoCierreIntervalo
import com.regtime.data.db.entities.RigorFocus
import com.regtime.data.db.entities.SesionFocoEntity
import com.regtime.data.db.entities.SyncMeta
import com.regtime.data.db.entities.TareaEntity
import com.regtime.data.db.entities.TipoEvento
import com.regtime.data.db.entities.TipoValidacion
import com.regtime.data.repo.DaySnapshotRepository
import com.regtime.domain.dia.ReglaException
import com.regtime.domain.gatekeeper.EstadoTarea
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Sesión viva tal como la ve la UI y la notificación. */
data class FocusVista(
    val sesion: SesionFocoEntity,
    val tarea: TareaEntity,
    val segundosValidos: Long,
    val segundosRequeridos: Long,
    /** Pausa manual: sesión ACTIVA sin intervalo abierto. */
    val enPausa: Boolean,
    /** Para el cronómetro de la notificación: elapsed de inicio del intervalo abierto, si corre. */
    val corriendoDesdeElapsed: Long?,
)

/**
 * Ciclo de vida de una sesión de Focus Timer (CU-04, Documentation/flujo_estado/focus-timer.md).
 *
 * El tiempo se deriva de intervalos persistidos. [adoptados] es memoria del proceso: un intervalo
 * abierto que no está ahí lo abrió un proceso que murió; se cierra de forma conservadora en su último
 * latido y se abre otro (o se abandona la sesión si pasaron más de 30 min). Kotlin es el único escritor.
 */
class FocusSessionManager(
    private val db: AppDatabase,
    private val repo: DaySnapshotRepository,
    private val clock: Clock,
) {
  private val mutex = Mutex()
  private val adoptados = HashSet<String>()

  // ---------- Consultas ----------

  /** Sesión viva tras reconciliar con el estado persistido; null si no hay. */
  suspend fun vista(): FocusVista? = exclusivo { ahora -> reconciliar(ahora) }

  /** Tick del servicio en primer plano: reconcilia y deja el latido. */
  suspend fun tick(): FocusVista? =
      exclusivo { ahora ->
        reconciliar(ahora)?.also { v ->
          abierto(v.sesion.id)?.let { db.focus().latido(it.id, ahora.wallMs) }
        }
      }

  // ---------- Comandos de la UI ----------

  suspend fun iniciar(tareaId: String): FocusVista =
      exclusivo { ahora ->
        val dia = repo.resolverDia(ahora)
        val tarea = db.tareas().porId(tareaId) ?: throw ReglaException(ReglaException.NO_ENCONTRADO, "Tarea no encontrada")
        if (tarea.fechaLogica != dia.fecha) throw ReglaException.regla("Solo se puede enfocar una tarea de hoy")
        if (tarea.tipoValidacion != TipoValidacion.FOCUS_TIMER) throw ReglaException.regla("Esta tarea no usa Focus Timer")
        if (tarea.estado == EstadoTarea.VERIFICADA) throw ReglaException(ReglaException.ESTADO_INVALIDO, "La tarea ya está verificada")

        reconciliar(ahora)?.let {
          if (it.tarea.id == tareaId) return@exclusivo it
          throw ReglaException(ReglaException.ESTADO_INVALIDO, "Ya hay una sesión de foco en «${it.tarea.titulo}»")
        }

        // RF-05 (c): en modo estricto el Focus Timer opera en REINICIAR.
        val rigor = if (repo.snapshot(ahora).modoEstricto) RigorFocus.REINICIAR else dia.perfil.rigorFocus
        val sesion =
            SesionFocoEntity(
                id = Uuid7.generate(ahora.wallMs),
                tareaId = tarea.id,
                fechaLogica = dia.fecha,
                rigorAplicado = rigor,
                iniciadoEn = ahora.wallMs,
                sync = SyncMeta.new(ahora.wallMs),
            )
        db.focus().upsertSesion(sesion)
        abrirIntervalo(sesion.id, ahora)
        cambiarTarea(tarea, EstadoTarea.EN_PROGRESO, ahora)
        auditarSesion(ahora, sesion, null, EstadoSesion.ACTIVA, rigor.name)
        checkNotNull(reconciliar(ahora))
      }

  suspend fun pausar(): FocusVista =
      exclusivo { ahora ->
        val v = viva(ahora)
        if (v.sesion.estado != EstadoSesion.ACTIVA) throw ReglaException(ReglaException.ESTADO_INVALIDO, "La sesión no está corriendo")
        abierto(v.sesion.id)?.let { cerrarIntervalo(it, ahora, MotivoCierreIntervalo.PAUSA_USUARIO) }
        checkNotNull(reconciliar(ahora))
      }

  suspend fun reanudar(): FocusVista =
      exclusivo { ahora ->
        val v = viva(ahora)
        when (v.sesion.estado) {
          EstadoSesion.ACTIVA -> if (abierto(v.sesion.id) == null) abrirIntervalo(v.sesion.id, ahora)
          EstadoSesion.PAUSADA_POR_APP -> activar(v.sesion, ahora)
          else -> Unit
        }
        checkNotNull(reconciliar(ahora))
      }

  suspend fun cancelar() {
    exclusivo { ahora ->
      val v = viva(ahora)
      abierto(v.sesion.id)?.let { cerrarIntervalo(it, ahora, MotivoCierreIntervalo.CANCELACION) }
      finalizar(v.sesion, EstadoSesion.CANCELADA, ahora)
      // CU-04 FA-03: la tarea vuelve a PENDIENTE (si ya venció, el motor lo deriva al leer).
      if (v.tarea.estado == EstadoTarea.EN_PROGRESO) cambiarTarea(v.tarea, EstadoTarea.PENDIENTE, ahora)
    }
  }

  /** Cierre con nota breve: solo con el tiempo mínimo cumplido (RN-02). */
  suspend fun cerrar(nota: String): EstadoTarea =
      exclusivo { ahora ->
        if (nota.isBlank()) throw ReglaException.validacion("Escribe una nota breve de lo que hiciste")
        val v = viva(ahora)
        if (v.segundosValidos < v.segundosRequeridos) {
          val faltan = (v.segundosRequeridos - v.segundosValidos + 59) / 60
          throw ReglaException.regla("Faltan $faltan min de foco válido")
        }
        abierto(v.sesion.id)?.let { cerrarIntervalo(it, ahora, MotivoCierreIntervalo.CIERRE) }
        finalizar(v.sesion, EstadoSesion.COMPLETADA, ahora)
        val tardia = v.tarea.horaLimite != null && ahora.wallMs > v.tarea.horaLimite
        val tarea =
            v.tarea.copy(
                estado = EstadoTarea.VERIFICADA,
                notaCierre = nota.trim(),
                completadaEn = ahora.wallMs,
                esTardia = tardia,
                sync = v.tarea.sync.touch(ahora.wallMs))
        db.tareas().upsert(tarea)
        repo.auditar(ahora, v.sesion.fechaLogica, TipoEvento.TAREA, "tareas_diarias", tarea.id, v.tarea.estado.name, EstadoTarea.VERIFICADA.name)
        EstadoTarea.VERIFICADA
      }

  // ---------- Eventos del monitor (regla 2) ----------

  /** Se abrió una app fuera de la lista blanca: PAUSAR conserva el acumulado, REINICIAR lo anula. */
  suspend fun alInfringir(packageName: String) {
    exclusivo { ahora ->
      val v = reconciliar(ahora) ?: return@exclusivo
      val s = v.sesion
      // Con el tiempo ya cumplido la sesión solo espera la nota de cierre.
      if (s.estado == EstadoSesion.LISTA_PARA_CIERRE) return@exclusivo
      val intervalos = db.focus().intervalos(s.id)
      val actualizados =
          intervalos.map {
            val cerrado =
                if (it.finEn == null) cerrarIntervaloEntidad(it, ahora, motivoInfraccion(s.rigorAplicado)) else it
            if (s.rigorAplicado == RigorFocus.REINICIAR && cerrado.valido) {
              cerrado.copy(valido = false, sync = cerrado.sync.touch(ahora.wallMs))
            } else cerrado
          }
      db.focus().upsertIntervalos(intervalos.zip(actualizados).filter { (antes, despues) -> antes != despues }.map { it.second })
      actualizados.forEach { adoptados.remove(it.id) }
      val pausada =
          s.copy(
              estado = EstadoSesion.PAUSADA_POR_APP,
              interrupcionesApp = s.interrupcionesApp + 1,
              segundosValidos = FocusCalc.segundosValidos(actualizados.map(::tramo), ahora),
              sync = s.sync.touch(ahora.wallMs))
      db.focus().upsertSesion(pausada)
      auditarSesion(ahora, s, s.estado, EstadoSesion.PAUSADA_POR_APP, "${s.rigorAplicado}:$packageName")
    }
  }

  /** Se volvió a una app permitida (o a la lista dura): la sesión pausada por app se reanuda. */
  suspend fun alVolverAPermitida() {
    exclusivo { ahora ->
      val v = reconciliar(ahora) ?: return@exclusivo
      if (v.sesion.estado == EstadoSesion.PAUSADA_POR_APP) activar(v.sesion, ahora)
    }
  }

  // ---------- Internos ----------

  private suspend fun <T> exclusivo(bloque: suspend (TimePoint) -> T): T =
      mutex.withLock { db.withTransaction { bloque(TimePoint.from(clock)) } }

  private suspend fun viva(ahora: TimePoint): FocusVista =
      reconciliar(ahora) ?: throw ReglaException(ReglaException.ESTADO_INVALIDO, "No hay una sesión de foco activa")

  private suspend fun reconciliar(ahora: TimePoint): FocusVista? {
    // Como máximo una viva (uq_sesion_viva): si hubiera más por un error previo, las demás se cancelan.
    val vivas = db.focus().vivas()
    vivas.drop(1).forEach { finalizar(it, EstadoSesion.CANCELADA, ahora) }
    var sesion = vivas.firstOrNull() ?: return null
    val tarea = checkNotNull(db.tareas().porId(sesion.tareaId))

    val huerfano = abierto(sesion.id)?.takeIf { it.id !in adoptados }
    if (huerfano != null) {
      val latido = huerfano.sync.updatedAt
      val cerrado =
          huerfano.copy(
              finEn = latido,
              finElapsed = FocusCalc.finConservador(tramo(huerfano), latido, ahora),
              motivoCierre = MotivoCierreIntervalo.REINICIO_PROCESO,
              sync = huerfano.sync.touch(ahora.wallMs))
      db.focus().upsertIntervalos(listOf(cerrado))
      if (sesion.estado != EstadoSesion.LISTA_PARA_CIERRE && FocusCalc.abandonada(latido, ahora)) {
        finalizar(sesion, EstadoSesion.ABANDONADA, ahora)
        if (tarea.estado == EstadoTarea.EN_PROGRESO) cambiarTarea(tarea, EstadoTarea.PENDIENTE, ahora)
        return null
      }
      abrirIntervalo(sesion.id, ahora)
    }

    val intervalos = db.focus().intervalos(sesion.id)
    val segundos = FocusCalc.segundosValidos(intervalos.map(::tramo), ahora)
    val requeridos = (tarea.minutosRequeridos ?: 0) * 60L
    if (sesion.estado == EstadoSesion.ACTIVA && segundos >= requeridos) {
      val lista = sesion.copy(estado = EstadoSesion.LISTA_PARA_CIERRE, segundosValidos = segundos, sync = sesion.sync.touch(ahora.wallMs))
      db.focus().upsertSesion(lista)
      auditarSesion(ahora, sesion, sesion.estado, lista.estado, null)
      sesion = lista
    }
    val corriendo = intervalos.lastOrNull { it.finEn == null }
    return FocusVista(
        sesion = sesion,
        tarea = tarea,
        segundosValidos = segundos,
        segundosRequeridos = requeridos,
        enPausa = sesion.estado == EstadoSesion.ACTIVA && corriendo == null,
        corriendoDesdeElapsed = corriendo?.takeIf { it.valido && it.bootCount == ahora.bootCount }?.inicioElapsed,
    )
  }

  private suspend fun abierto(sesionId: String): IntervaloFocoEntity? =
      db.focus().intervalos(sesionId).lastOrNull { it.finEn == null }

  private suspend fun abrirIntervalo(sesionId: String, ahora: TimePoint) {
    val intervalo =
        IntervaloFocoEntity(
            id = Uuid7.generate(ahora.wallMs),
            sesionId = sesionId,
            inicioEn = ahora.wallMs,
            inicioElapsed = ahora.elapsedMs,
            bootCount = ahora.bootCount,
            sync = SyncMeta.new(ahora.wallMs),
        )
    db.focus().upsertIntervalos(listOf(intervalo))
    adoptados += intervalo.id
  }

  private suspend fun cerrarIntervalo(i: IntervaloFocoEntity, ahora: TimePoint, motivo: MotivoCierreIntervalo) {
    db.focus().upsertIntervalos(listOf(cerrarIntervaloEntidad(i, ahora, motivo)))
    adoptados -= i.id
  }

  private fun cerrarIntervaloEntidad(i: IntervaloFocoEntity, ahora: TimePoint, motivo: MotivoCierreIntervalo) =
      i.copy(
          finEn = ahora.wallMs,
          finElapsed =
              if (i.bootCount == ahora.bootCount) ahora.elapsedMs
              else FocusCalc.finConservador(tramo(i), i.sync.updatedAt, ahora),
          motivoCierre = motivo,
          sync = i.sync.touch(ahora.wallMs))

  private suspend fun activar(sesion: SesionFocoEntity, ahora: TimePoint) {
    db.focus().upsertSesion(sesion.copy(estado = EstadoSesion.ACTIVA, sync = sesion.sync.touch(ahora.wallMs)))
    if (abierto(sesion.id) == null) abrirIntervalo(sesion.id, ahora)
    auditarSesion(ahora, sesion, sesion.estado, EstadoSesion.ACTIVA, null)
  }

  private suspend fun finalizar(sesion: SesionFocoEntity, estado: EstadoSesion, ahora: TimePoint) {
    val segundos = FocusCalc.segundosValidos(db.focus().intervalos(sesion.id).map(::tramo), ahora)
    db.focus()
        .upsertSesion(
            sesion.copy(
                estado = estado,
                segundosValidos = segundos,
                finalizadoEn = ahora.wallMs,
                sync = sesion.sync.touch(ahora.wallMs)))
    auditarSesion(ahora, sesion, sesion.estado, estado, null)
  }

  private suspend fun cambiarTarea(tarea: TareaEntity, estado: EstadoTarea, ahora: TimePoint) {
    if (tarea.estado == estado) return
    db.tareas().upsert(tarea.copy(estado = estado, sync = tarea.sync.touch(ahora.wallMs)))
    repo.auditar(ahora, tarea.fechaLogica, TipoEvento.TAREA, "tareas_diarias", tarea.id, tarea.estado.name, estado.name)
  }

  private suspend fun auditarSesion(ahora: TimePoint, s: SesionFocoEntity, de: EstadoSesion?, a: EstadoSesion, motivo: String?) {
    repo.auditar(ahora, s.fechaLogica, TipoEvento.SESION_FOCO, "sesiones_foco", s.id, de?.name, a.name, motivo)
  }

  private fun motivoInfraccion(rigor: RigorFocus) =
      if (rigor == RigorFocus.REINICIAR) MotivoCierreIntervalo.REINICIO_RIGOR else MotivoCierreIntervalo.APP_PROHIBIDA

  private fun tramo(i: IntervaloFocoEntity) =
      Tramo(i.inicioEn, i.inicioElapsed, i.bootCount, i.finElapsed, i.valido)
}
