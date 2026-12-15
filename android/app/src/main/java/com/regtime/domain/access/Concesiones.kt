package com.regtime.domain.access

import com.regtime.core.id.Uuid7
import com.regtime.core.time.Deadline
import com.regtime.core.time.TimePoint
import com.regtime.data.db.AppDatabase
import com.regtime.data.db.entities.ConcesionEntity
import com.regtime.data.db.entities.OrigenConcesion
import com.regtime.data.db.entities.SyncMeta
import com.regtime.data.db.entities.TipoEvento
import com.regtime.data.repo.DaySnapshotRepository
import java.time.LocalDate

/**
 * RN-10: concesión de ocio para toda la categoría ENTRETENIMIENTO (package_name NULL), medida con
 * reloj de pared y monotónico. El fin de la ventana de ocio no se recorta aquí: la fila 7 del
 * Gatekeeper bloquea al salir de la ventana y revoca la concesión.
 */
object Concesiones {
  suspend fun crear(
      db: AppDatabase,
      repo: DaySnapshotRepository,
      ahora: TimePoint,
      fecha: LocalDate,
      duracionMin: Int,
      origen: OrigenConcesion,
      motivo: String?,
  ): ConcesionEntity {
    val hasta = Deadline.after(ahora, duracionMin * 60_000L)
    val concesion =
        ConcesionEntity(
            id = Uuid7.generate(ahora.wallMs),
            fechaLogica = fecha,
            packageName = null,
            desde = ahora.wallMs,
            hasta = hasta.wallMs,
            hastaElapsed = hasta.elapsedMs,
            bootCount = hasta.bootCount,
            origen = origen,
            sync = SyncMeta.new(ahora.wallMs),
        )
    db.concesiones().insertar(concesion)
    repo.auditar(ahora, fecha, TipoEvento.CONCESION, "concesiones_ocio", concesion.id, aEstado = origen.name, motivo = motivo)
    return concesion
  }
}
