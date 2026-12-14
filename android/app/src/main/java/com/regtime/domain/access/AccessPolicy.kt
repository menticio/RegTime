package com.regtime.domain.access

import com.regtime.core.id.Uuid7
import com.regtime.core.time.Deadline
import com.regtime.data.db.AppDatabase
import com.regtime.data.db.entities.ConcesionEntity
import com.regtime.data.db.entities.OrigenConcesion
import com.regtime.data.db.entities.SyncMeta
import com.regtime.data.db.entities.TipoEvento
import com.regtime.data.repo.DaySnapshotRepository
import com.regtime.domain.focus.FocusSessionManager
import com.regtime.domain.gatekeeper.Accion
import com.regtime.domain.gatekeeper.CategoriaApp
import com.regtime.domain.gatekeeper.Decision
import com.regtime.domain.gatekeeper.GatekeeperEngine
import com.regtime.domain.gatekeeper.ReasonCode
import com.regtime.domain.recordatorio.AvisoObligacion
import com.regtime.domain.recordatorio.RecordatorioService

/**
 * Orquesta una decisión de acceso (Documentation/03-arquitectura-alto-nivel.md §3.1):
 * snapshot → GatekeeperEngine → efectos persistentes (concesiones, revocaciones, auditoría).
 * Los efectos visuales (HOME + BlockActivity) los ejecuta el servicio de plataforma.
 */
class AccessPolicy(
    private val db: AppDatabase,
    private val repo: DaySnapshotRepository,
    private val focus: FocusSessionManager,
    private val recordatorios: RecordatorioService? = null,
    private val aviso: AvisoObligacion? = null,
) {

  suspend fun decidir(packageName: String): Decision {
    val snapshot = repo.snapshot()
    val decision = GatekeeperEngine.evaluar(snapshot, packageName)
    val ahora = snapshot.ahora

    if (decision.concesionesARevocar.isNotEmpty()) {
      db.concesiones().revocar(decision.concesionesARevocar, ahora.wallMs)
      decision.concesionesARevocar.forEach {
        repo.auditar(ahora, snapshot.fechaLogica, TipoEvento.CONCESION, "concesiones_ocio", it, aEstado = "REVOCADA", motivo = decision.motivo.name)
      }
    }

    when (decision.accion) {
      Accion.PERMITIR_CON_CONCESION_DIRECTA -> {
        val dia = repo.resolverDia(ahora)
        val hasta = Deadline.after(ahora, dia.perfil.duracionConcesionMin * 60_000L)
        val id = Uuid7.generate(ahora.wallMs)
        db.concesiones()
            .insertar(
                ConcesionEntity(
                    id = id,
                    fechaLogica = snapshot.fechaLogica,
                    packageName = null,
                    desde = ahora.wallMs,
                    hasta = hasta.wallMs,
                    hastaElapsed = hasta.elapsedMs,
                    bootCount = hasta.bootCount,
                    origen = OrigenConcesion.DIRECTA,
                    sync = SyncMeta.new(ahora.wallMs),
                ))
        repo.auditar(ahora, snapshot.fechaLogica, TipoEvento.CONCESION, "concesiones_ocio", id, aEstado = "DIRECTA", motivo = packageName)
      }
      Accion.BLOQUEAR, Accion.PAUSAR_FOCUS_Y_BLOQUEAR, Accion.PEDIR_RETO ->
          repo.auditar(
              ahora,
              snapshot.fechaLogica,
              TipoEvento.BLOQUEO,
              entidad = "app",
              entidadId = packageName,
              aEstado = decision.accion.name,
              motivo = decision.motivos.joinToString(","))
      Accion.PERMITIR -> Unit
    }
    // Regla 2: la infracción pausa o reinicia la sesión; cualquier app permitida la reanuda.
    if (snapshot.focus != null) {
      if (decision.accion == Accion.PAUSAR_FOCUS_Y_BLOQUEAR) focus.alInfringir(packageName) else focus.alVolverAPermitida()
    }
    // CU-06: uso neutro (no lista dura) con obligaciones de empresa pendientes.
    val categoria = snapshot.categorias[packageName] ?: CategoriaApp.NEUTRA
    if (recordatorios != null &&
        aviso != null &&
        decision.accion == Accion.PERMITIR &&
        decision.motivo == ReasonCode.SIN_RESTRICCION &&
        (categoria == CategoriaApp.NEUTRA || categoria == CategoriaApp.APRENDIZAJE)) {
      recordatorios.quizasRecordar(snapshot)?.let(aviso::mostrar)
    }
    return decision
  }
}
