package com.regtime.domain.strikes

import androidx.room.withTransaction
import com.regtime.core.id.Uuid7
import com.regtime.core.time.Deadline
import com.regtime.data.db.AppDatabase
import com.regtime.data.db.entities.AlcanceBloqueo
import com.regtime.data.db.entities.StrikeEntity
import com.regtime.data.db.entities.SyncMeta
import com.regtime.data.db.entities.TipoEvento
import com.regtime.data.repo.DaySnapshotRepository
import com.regtime.domain.dia.ReglaException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Resultado visible: advertencia (sin alcance) o bloqueo hasta [hastaMs]. */
data class StrikeRegistrado(
    val id: String,
    val ciclo: Int,
    val numero: Int,
    val alcance: AlcanceBloqueo?,
    val hastaMs: Long?,
)

/**
 * StrikeManager (CU-09, RN-04): registra el strike, aplica el enfriamiento o el bloqueo del día y
 * revoca las concesiones de ocio vigentes. El Gatekeeper (fila 1) lee el bloqueo desde el snapshot.
 */
class StrikeService(private val db: AppDatabase, private val repo: DaySnapshotRepository) {
  private val mutex = Mutex()

  suspend fun registrar(packageName: String, puntuacion: Double): StrikeRegistrado =
      mutex.withLock {
        val dia = repo.resolverDia()
        val ahora = dia.ahora
        val delDia = db.strikes().delDia(dia.fecha)
        val siguiente = ReglasStrike.siguiente(delDia, ahora)
        val hasta: Deadline? =
            when (siguiente.alcance) {
              null -> null
              AlcanceBloqueo.ENFRIAMIENTO -> Deadline.after(ahora, dia.perfil.enfriamientoMinStrike3 * 60_000L)
              // Hasta el despertar siguiente (fin del día lógico, RN-07), medido también en monotónico.
              AlcanceBloqueo.EXTENDIDO_DIA ->
                  Deadline.after(ahora, (repo.inicioDia(dia.fecha.plusDays(1)) - ahora.wallMs).coerceAtLeast(60_000L))
            }
        val strike =
            StrikeEntity(
                id = Uuid7.generate(ahora.wallMs),
                fechaLogica = dia.fecha,
                ciclo = siguiente.ciclo,
                numero = siguiente.numero,
                packageName = packageName,
                puntuacion = puntuacion,
                ocurridoEn = ahora.wallMs,
                alcance = siguiente.alcance,
                bloqueadoHasta = hasta?.wallMs,
                bloqueadoHastaElapsed = hasta?.elapsedMs,
                bootCount = hasta?.bootCount,
                sync = SyncMeta.new(ahora.wallMs),
            )
        db.withTransaction {
          db.strikes().insertar(strike)
          repo.auditar(
              ahora,
              dia.fecha,
              TipoEvento.STRIKE,
              "eventos_strike",
              strike.id,
              aEstado = siguiente.alcance?.name ?: "ADVERTENCIA",
              motivo = "ciclo ${siguiente.ciclo}, strike ${siguiente.numero}: $packageName")
          if (siguiente.alcance != null) {
            // RN-10: una regla de mayor prioridad anula las concesiones vigentes.
            val vigentes = db.concesiones().vigentesDelDia(dia.fecha).filter { it.hasta > ahora.wallMs }.map { it.id }
            if (vigentes.isNotEmpty()) {
              db.concesiones().revocar(vigentes, ahora.wallMs)
              vigentes.forEach {
                repo.auditar(ahora, dia.fecha, TipoEvento.CONCESION, "concesiones_ocio", it, aEstado = "REVOCADA", motivo = "STRIKE")
              }
            }
          }
        }
        StrikeRegistrado(strike.id, strike.ciclo, strike.numero, strike.alcance, strike.bloqueadoHasta)
      }

  suspend fun delDia(): List<StrikeEntity> = db.strikes().delDia(repo.resolverDia().fecha)

  /** FA-02: queda marcado para ajustar el umbral; el strike no se revierte. */
  suspend fun reportarFalsoPositivo(strikeId: String) {
    val strike = db.strikes().porId(strikeId)?.takeIf { it.sync.deletedAt == null }
        ?: throw ReglaException(ReglaException.NO_ENCONTRADO, "Strike no encontrado")
    if (strike.falsoPositivo) return
    val ahora = repo.resolverDia().ahora
    db.strikes().upsert(strike.copy(falsoPositivo = true, sync = strike.sync.touch(ahora.wallMs)))
    repo.auditar(ahora, strike.fechaLogica, TipoEvento.STRIKE, "eventos_strike", strike.id, aEstado = "FALSO_POSITIVO_REPORTADO")
  }
}
