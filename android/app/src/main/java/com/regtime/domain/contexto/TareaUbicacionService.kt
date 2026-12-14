package com.regtime.domain.contexto

import androidx.room.withTransaction
import com.regtime.data.db.AppDatabase
import com.regtime.data.db.entities.TareaEntity
import com.regtime.data.db.entities.TipoEvento
import com.regtime.data.db.entities.TipoValidacion
import com.regtime.data.repo.DaySnapshotRepository
import com.regtime.domain.dia.ReglaException
import com.regtime.domain.gatekeeper.EstadoTarea
import org.json.JSONObject

/** Puerto de plataforma: sensores para validar una tarea UBICACION. */
interface SensorUbicacion {
  /** SSID conectado ahora (normalizado) o null. */
  suspend fun ssid(): String?

  /** Ubicación actual o null si no llega a tiempo (CU-05: timeout 15 s). */
  suspend fun lectura(timeoutMs: Long): Lectura?
}

/** Resultado visible para la UI. SIN_SENAL habilita la alternativa técnica (RN-06). */
enum class ResultadoTareaUbicacion { VERIFICADA, PENDIENTE_VALIDACION_TECNICA, SIN_SENAL }

/** CU-05 pasos 3–4 y RF-09: completar una tarea UBICACION. */
class TareaUbicacionService(
    private val db: AppDatabase,
    private val repo: DaySnapshotRepository,
    private val sensor: SensorUbicacion,
) {
  companion object {
    const val TIMEOUT_MS = 15_000L
    private const val CLAVE_FALLO = "falloTecnicoEn"
  }

  /**
   * @param alternativaTecnica texto = el usuario completó la alternativa tras un fallo técnico de hoy
   *   (solo se acepta si ese fallo quedó registrado); la tarea queda PENDIENTE_VALIDACION_TECNICA y el
   *   cupo RN-09 lo aplica el Gatekeeper.
   */
  suspend fun completar(tareaId: String, alternativaTecnica: String?): ResultadoTareaUbicacion {
    val dia = repo.resolverDia()
    val tarea = tareaDeHoy(tareaId, dia.fecha.toString())
    if (tarea.estado == EstadoTarea.VERIFICADA) return ResultadoTareaUbicacion.VERIFICADA
    val evidencia = tarea.evidenciaJson?.let(::JSONObject) ?: JSONObject()

    if (alternativaTecnica != null) {
      if (alternativaTecnica.isBlank()) throw ReglaException.validacion("Indica qué alternativa completaste")
      if (!evidencia.has(CLAVE_FALLO)) {
        throw ReglaException.regla("La alternativa solo está disponible tras un fallo de señal")
      }
      guardar(tarea, EstadoTarea.PENDIENTE_VALIDACION_TECNICA, evidencia.put("alternativa", alternativaTecnica.trim()), dia.ahora.wallMs, alternativaTecnica.trim())
      return ResultadoTareaUbicacion.PENDIENTE_VALIDACION_TECNICA
    }

    val zonaId = tarea.zonaRequeridaId ?: throw ReglaException.regla("La tarea no tiene zona requerida")
    val zona = db.zonas().porId(zonaId)?.takeIf { it.sync.deletedAt == null }
        ?: throw ReglaException(ReglaException.NO_ENCONTRADO, "La zona de la tarea ya no existe")
    val requerida =
        ZonaRequerida(
            zona.nombre,
            zona.latitud,
            zona.longitud,
            zona.radioMetros,
            db.zonas().redes().filter { it.zonaId == zonaId }.map { it.ssid }.toSet())

    val ssid = sensor.ssid()
    val lectura =
        if (ssid != null && ssid in requerida.ssids || requerida.latitud == null) null else sensor.lectura(TIMEOUT_MS)
    val ahora = repo.resolverDia().ahora

    return when (ValidadorUbicacion.evaluar(requerida, ssid, lectura)) {
      ResultadoUbicacion.VERIFICADA_WIFI -> {
        guardar(tarea, EstadoTarea.VERIFICADA, evidencia.put("metodo", "WIFI"), ahora.wallMs)
        ResultadoTareaUbicacion.VERIFICADA
      }
      ResultadoUbicacion.VERIFICADA_GPS -> {
        guardar(tarea, EstadoTarea.VERIFICADA, evidencia.put("metodo", "GPS").put("precision", lectura!!.precisionM.toDouble()), ahora.wallMs)
        ResultadoTareaUbicacion.VERIFICADA
      }
      ResultadoUbicacion.SIN_SENAL -> {
        guardar(tarea, tarea.estado, evidencia.put(CLAVE_FALLO, ahora.wallMs), ahora.wallMs)
        ResultadoTareaUbicacion.SIN_SENAL
      }
      ResultadoUbicacion.SIMULADA -> {
        repo.auditar(ahora, dia.fecha, TipoEvento.MANIPULACION, "tareas_diarias", tarea.id, motivo = "ubicacion_simulada")
        throw ReglaException.regla("Ubicación simulada: no se acepta")
      }
      ResultadoUbicacion.FUERA_DE_ZONA ->
          throw ReglaException.regla(
              if (requerida.latitud == null) "Conéctate a la red Wi-Fi de «${zona.nombre}»" else "Estás fuera de «${zona.nombre}»")
    }
  }

  private suspend fun tareaDeHoy(tareaId: String, fecha: String): TareaEntity {
    val tarea = db.tareas().porId(tareaId)?.takeIf { it.sync.deletedAt == null }
        ?: throw ReglaException(ReglaException.NO_ENCONTRADO, "Tarea no encontrada")
    if (tarea.fechaLogica.toString() != fecha) throw ReglaException.regla("Solo se pueden completar tareas de hoy")
    if (tarea.tipoValidacion != TipoValidacion.UBICACION) throw ReglaException.regla("Esta tarea se valida con ${tarea.tipoValidacion}")
    return tarea
  }

  private suspend fun guardar(t: TareaEntity, estado: EstadoTarea, evidencia: JSONObject, ahoraMs: Long, motivo: String? = null) {
    val verificada = estado == EstadoTarea.VERIFICADA
    val nueva =
        t.copy(
            estado = estado,
            evidenciaJson = evidencia.toString(),
            completadaEn = if (verificada || estado == EstadoTarea.PENDIENTE_VALIDACION_TECNICA) ahoraMs else t.completadaEn,
            esTardia = t.esTardia || (verificada && t.horaLimite != null && ahoraMs > t.horaLimite),
            sync = t.sync.touch(ahoraMs))
    db.withTransaction {
      db.tareas().upsert(nueva)
      if (t.estado != estado) {
        val dia = repo.resolverDia()
        repo.auditar(dia.ahora, t.fechaLogica, TipoEvento.TAREA, "tareas_diarias", t.id, t.estado.name, estado.name, motivo)
      }
    }
  }
}
