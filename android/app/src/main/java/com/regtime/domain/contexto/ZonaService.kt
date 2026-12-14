package com.regtime.domain.contexto

import androidx.room.withTransaction
import com.regtime.core.id.Uuid7
import com.regtime.data.db.AppDatabase
import com.regtime.data.db.entities.SyncMeta
import com.regtime.data.db.entities.TipoContextoZona
import com.regtime.data.db.entities.ZonaEntity
import com.regtime.data.db.entities.ZonaWifiEntity
import com.regtime.data.repo.DaySnapshotRepository
import com.regtime.domain.dia.ReglaException

data class ZonaConRedes(val zona: ZonaEntity, val ssids: List<String>)

data class ZonaNueva(
    val id: String?,
    val nombre: String,
    val tipo: TipoContextoZona,
    val latitud: Double?,
    val longitud: Double?,
    val radioMetros: Int,
    val ssids: List<String>,
)

/** RF-03 / CU-01: zonas CASA/EMPRESA con coordenadas y/o redes Wi-Fi. */
class ZonaService(private val db: AppDatabase, private val repo: DaySnapshotRepository, private val tracker: ContextTracker) {

  companion object {
    /** DDL: radio_metros >= 100 (las geocercas más pequeñas son poco fiables). */
    val RADIO_METROS = 100..5_000
  }

  suspend fun zonas(): List<ZonaConRedes> {
    val redes = db.zonas().redes().groupBy({ it.zonaId }, { it.ssid })
    return db.zonas().activas().map { ZonaConRedes(it, redes[it.id].orEmpty().sorted()) }
  }

  suspend fun guardar(z: ZonaNueva): ZonaConRedes {
    if (z.nombre.isBlank()) throw ReglaException.validacion("La zona necesita un nombre")
    if ((z.latitud == null) != (z.longitud == null)) throw ReglaException.validacion("Indica latitud y longitud juntas")
    if (z.latitud != null && (z.latitud !in -90.0..90.0 || z.longitud!! !in -180.0..180.0)) {
      throw ReglaException.validacion("Coordenadas inválidas")
    }
    if (z.radioMetros !in RADIO_METROS) throw ReglaException.validacion("El radio debe estar entre 100 y 5000 m")
    val ssids = z.ssids.mapNotNull { ContextoDeriver.normalizarSsid(it) }.distinct()
    if (z.latitud == null && ssids.isEmpty()) throw ReglaException.validacion("La zona necesita coordenadas o al menos una red Wi-Fi")

    val ahora = repo.resolverDia().ahora.wallMs
    val guardada =
        db.withTransaction {
          val previa = z.id?.let { db.zonas().porId(it) }?.takeIf { it.sync.deletedAt == null }
          val zona =
              ZonaEntity(
                  id = previa?.id ?: Uuid7.generate(ahora),
                  nombre = z.nombre.trim(),
                  tipoContexto = z.tipo,
                  latitud = z.latitud,
                  longitud = z.longitud,
                  radioMetros = z.radioMetros,
                  sync = previa?.sync?.touch(ahora) ?: SyncMeta.new(ahora),
              )
          db.zonas().upsert(zona)
          db.zonas().borrarRedes(zona.id)
          db.zonas().insertarRedes(ssids.map { ZonaWifiEntity(zona.id, it) })
          ZonaConRedes(zona, ssids.sorted())
        }
    tracker.invalidarZonas()
    return guardada
  }

  suspend fun eliminar(id: String) {
    val ahora = repo.resolverDia().ahora.wallMs
    db.withTransaction {
      val zona = db.zonas().porId(id)?.takeIf { it.sync.deletedAt == null }
          ?: throw ReglaException(ReglaException.NO_ENCONTRADO, "Zona no encontrada")
      db.zonas().upsert(zona.copy(sync = zona.sync.softDelete(ahora)))
      db.zonas().borrarRedes(id)
    }
    tracker.invalidarZonas()
  }
}
