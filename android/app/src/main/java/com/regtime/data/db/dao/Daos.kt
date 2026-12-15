package com.regtime.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.regtime.data.db.entities.AppClasificadaEntity
import com.regtime.data.db.entities.CheckinNocturnoEntity
import com.regtime.data.db.entities.ConcesionEntity
import com.regtime.data.db.entities.EstadoSesion
import com.regtime.data.db.entities.EventoAuditoriaEntity
import com.regtime.data.db.entities.IntentoRetoEntity
import com.regtime.data.db.entities.IntervaloFocoEntity
import com.regtime.data.db.entities.OverridePerfilEntity
import com.regtime.data.db.entities.PasoRutinaEntity
import com.regtime.data.db.entities.PerfilEntity
import com.regtime.data.db.entities.RecordatorioEntity
import com.regtime.data.db.entities.RegistroRutinaEntity
import com.regtime.data.db.entities.ResumenJornadaEntity
import com.regtime.data.db.entities.RetoInglesEntity
import com.regtime.data.db.entities.SesionFocoEntity
import com.regtime.data.db.entities.StrikeEntity
import com.regtime.data.db.entities.TareaEntity
import com.regtime.data.db.entities.TipoEvento
import com.regtime.data.db.entities.ZonaEntity
import com.regtime.data.db.entities.ZonaWifiEntity
import java.time.LocalDate

@Dao
interface PerfilDao {
  @Query("SELECT * FROM perfiles_horarios WHERE deleted_at IS NULL ORDER BY nombre")
  suspend fun activos(): List<PerfilEntity>

  @Query("SELECT * FROM perfiles_horarios WHERE id = :id") suspend fun porId(id: String): PerfilEntity?

  @Upsert suspend fun upsert(perfil: PerfilEntity)

  @Query("SELECT * FROM override_perfil WHERE fecha_logica = :fecha AND deleted_at IS NULL")
  suspend fun override(fecha: LocalDate): OverridePerfilEntity?

  @Upsert suspend fun upsertOverride(override: OverridePerfilEntity)

  @Query("SELECT * FROM override_perfil WHERE fecha_logica = :fecha")
  suspend fun overrideIncluyendoBorrado(fecha: LocalDate): OverridePerfilEntity?
}

@Dao
interface AppClasificadaDao {
  @Query("SELECT * FROM apps_clasificadas WHERE deleted_at IS NULL") suspend fun todas(): List<AppClasificadaEntity>

  @Upsert suspend fun upsertAll(apps: List<AppClasificadaEntity>)

  /** Apps que la protección visual escanea (CU-09). */
  @Query("SELECT package_name FROM apps_clasificadas WHERE es_riesgo_visual = 1 AND deleted_at IS NULL")
  suspend fun riesgoVisual(): List<String>
}

@Dao
interface RutinaDao {
  @Query("SELECT * FROM pasos_rutina WHERE perfil_id = :perfilId AND activo = 1 AND deleted_at IS NULL ORDER BY orden")
  suspend fun pasosActivos(perfilId: String): List<PasoRutinaEntity>

  @Upsert suspend fun upsertPasos(pasos: List<PasoRutinaEntity>)

  @Query("SELECT * FROM registro_rutina WHERE fecha_logica = :fecha AND deleted_at IS NULL")
  suspend fun registros(fecha: LocalDate): List<RegistroRutinaEntity>

  @Upsert suspend fun upsertRegistro(registro: RegistroRutinaEntity)
}

@Dao
interface CheckinDao {
  @Query("SELECT * FROM checkins_nocturnos WHERE fecha_logica_objetivo = :fecha AND deleted_at IS NULL")
  suspend fun para(fecha: LocalDate): CheckinNocturnoEntity?

  @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertar(checkin: CheckinNocturnoEntity)

  /** El primer día de uso no hay check-in previo: no se penaliza con modo estricto. */
  @Query("SELECT EXISTS(SELECT 1 FROM checkins_nocturnos WHERE fecha_logica_objetivo < :fecha AND deleted_at IS NULL)")
  suspend fun hayAnteriorA(fecha: LocalDate): Boolean
}

@Dao
interface TareaDao {
  @Query("SELECT * FROM tareas_diarias WHERE fecha_logica = :fecha AND deleted_at IS NULL ORDER BY id")
  suspend fun delDia(fecha: LocalDate): List<TareaEntity>

  @Query("SELECT * FROM tareas_diarias WHERE id = :id") suspend fun porId(id: String): TareaEntity?

  @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertar(tareas: List<TareaEntity>)

  @Upsert suspend fun upsert(tarea: TareaEntity)

  @Query(
      "SELECT COUNT(*) FROM tareas_diarias WHERE fecha_logica = :fecha AND estado = 'POSPUESTA' AND deleted_at IS NULL")
  suspend fun pospuestasDelDia(fecha: LocalDate): Int
}

@Dao
interface FocusDao {
  @Query(
      "SELECT * FROM sesiones_foco WHERE estado IN ('ACTIVA', 'PAUSADA_POR_APP', 'LISTA_PARA_CIERRE') " +
          "AND deleted_at IS NULL ORDER BY iniciado_en DESC")
  suspend fun vivas(): List<SesionFocoEntity>

  @Query("SELECT * FROM sesiones_foco WHERE id = :id") suspend fun porId(id: String): SesionFocoEntity?

  @Upsert suspend fun upsertSesion(sesion: SesionFocoEntity)

  @Query("SELECT * FROM intervalos_foco WHERE sesion_id = :sesionId AND deleted_at IS NULL ORDER BY inicio_en")
  suspend fun intervalos(sesionId: String): List<IntervaloFocoEntity>

  @Upsert suspend fun upsertIntervalos(intervalos: List<IntervaloFocoEntity>)

  /**
   * Latido del intervalo abierto: solo mueve updated_at (no incrementa version, no es un cambio
   * para sincronizar). Sirve para cerrar de forma conservadora tras un reinicio (focus-timer.md §3).
   */
  @Query("UPDATE intervalos_foco SET updated_at = :ahora WHERE id = :id AND fin_en IS NULL")
  suspend fun latido(id: String, ahora: Long)

  @Query(
      "SELECT COALESCE(SUM(segundos_validos), 0) FROM sesiones_foco WHERE tarea_id = :tareaId AND estado = :estado")
  suspend fun segundosPorEstado(tareaId: String, estado: EstadoSesion): Long
}

@Dao
interface RecordatorioDao {
  @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertar(r: RecordatorioEntity)

  @Upsert suspend fun upsert(r: RecordatorioEntity)

  @Query(
      "SELECT r.* FROM recordatorios_obligacion r JOIN tareas_diarias t ON t.id = r.tarea_id " +
          "WHERE t.fecha_logica = :fecha AND r.deleted_at IS NULL ORDER BY r.mostrado_en")
  suspend fun delDia(fecha: LocalDate): List<RecordatorioEntity>

  @Query(
      "SELECT * FROM recordatorios_obligacion WHERE tarea_id = :tareaId AND deleted_at IS NULL " +
          "ORDER BY mostrado_en DESC LIMIT 1")
  suspend fun ultimo(tareaId: String): RecordatorioEntity?
}

@Dao
interface ConcesionDao {
  @Query("SELECT * FROM concesiones_ocio WHERE fecha_logica = :fecha AND revocada_en IS NULL AND deleted_at IS NULL")
  suspend fun vigentesDelDia(fecha: LocalDate): List<ConcesionEntity>

  @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertar(concesion: ConcesionEntity)

  @Query(
      "UPDATE concesiones_ocio SET revocada_en = :ahora, updated_at = :ahora, version = version + 1 " +
          "WHERE id IN (:ids) AND revocada_en IS NULL")
  suspend fun revocar(ids: List<String>, ahora: Long)
}

@Dao
interface AuditoriaDao {
  @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertar(evento: EventoAuditoriaEntity)

  @Query("SELECT EXISTS(SELECT 1 FROM eventos_auditoria WHERE fecha_logica = :fecha AND tipo = :tipo)")
  suspend fun hayEvento(fecha: LocalDate, tipo: TipoEvento): Boolean

  @Query("SELECT * FROM eventos_auditoria WHERE fecha_logica = :fecha ORDER BY ocurrido_en DESC LIMIT :limite")
  suspend fun delDia(fecha: LocalDate, limite: Int): List<EventoAuditoriaEntity>

  @Query("SELECT * FROM eventos_auditoria WHERE tipo = :tipo ORDER BY ocurrido_en DESC LIMIT 1")
  suspend fun ultimo(tipo: TipoEvento): EventoAuditoriaEntity?
}

@Dao
interface ZonaDao {
  @Query("SELECT * FROM zonas_contexto WHERE deleted_at IS NULL ORDER BY nombre") suspend fun activas(): List<ZonaEntity>

  @Query("SELECT * FROM zonas_contexto WHERE id = :id") suspend fun porId(id: String): ZonaEntity?

  @Upsert suspend fun upsert(zona: ZonaEntity)

  @Query("SELECT * FROM zonas_wifi") suspend fun redes(): List<ZonaWifiEntity>

  @Query("DELETE FROM zonas_wifi WHERE zona_id = :zonaId") suspend fun borrarRedes(zonaId: String)

  @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertarRedes(redes: List<ZonaWifiEntity>)
}

/** Cantidad de términos por caja Leitner. */
data class ConteoCaja(val caja: Int, val cantidad: Int)

@Dao
interface RetoDao {
  @Query("SELECT COUNT(*) FROM retos_ingles WHERE deleted_at IS NULL") suspend fun total(): Int

  @Query("SELECT * FROM retos_ingles WHERE deleted_at IS NULL") suspend fun activos(): List<RetoInglesEntity>

  @Query("SELECT * FROM retos_ingles WHERE id = :id") suspend fun porId(id: String): RetoInglesEntity?

  /** La semilla se fusiona por término: los existentes (y su progreso) no se tocan. */
  @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertarSemilla(retos: List<RetoInglesEntity>)

  @Upsert suspend fun upsert(reto: RetoInglesEntity)

  @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertarIntento(intento: IntentoRetoEntity)

  @Query("SELECT * FROM intentos_reto WHERE reto_id = :retoId ORDER BY ocurrido_en") suspend fun intentos(retoId: String): List<IntentoRetoEntity>

  @Query(
      "SELECT caja_leitner AS caja, COUNT(*) AS cantidad FROM retos_ingles WHERE deleted_at IS NULL GROUP BY caja_leitner")
  suspend fun porCaja(): List<ConteoCaja>

  @Query("SELECT COUNT(*) FROM intentos_reto WHERE aprobado = 1 AND ocurrido_en >= :desde") suspend fun aciertosDesde(desde: Long): Int
}

@Dao
interface ResumenDao {
  @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertar(resumen: ResumenJornadaEntity)

  @Query("SELECT * FROM resumen_jornada WHERE fecha_logica >= :desde AND deleted_at IS NULL ORDER BY fecha_logica DESC")
  suspend fun desde(desde: LocalDate): List<ResumenJornadaEntity>

  @Query("SELECT fecha_logica FROM resumen_jornada") suspend fun fechasCerradas(): List<LocalDate>

  /** Días lógicos con actividad registrada antes de [hoy]. */
  @Query(
      "SELECT DISTINCT fecha_logica FROM (" +
          "SELECT fecha_logica FROM eventos_auditoria UNION SELECT fecha_logica FROM tareas_diarias " +
          "UNION SELECT fecha_logica FROM registro_rutina UNION SELECT fecha_logica FROM sesiones_foco " +
          "UNION SELECT fecha_logica FROM eventos_strike " +
          "UNION SELECT fecha_logica_objetivo FROM checkins_nocturnos) WHERE fecha_logica < :hoy ORDER BY fecha_logica")
  suspend fun diasConActividadAntesDe(hoy: LocalDate): List<LocalDate>

  @Query(
      "SELECT COALESCE(SUM(segundos_validos), 0) FROM sesiones_foco " +
          "WHERE fecha_logica = :fecha AND estado = 'COMPLETADA' AND deleted_at IS NULL")
  suspend fun segundosFocoCompletados(fecha: LocalDate): Long

  @Query("SELECT COUNT(*) FROM eventos_auditoria WHERE fecha_logica = :fecha AND tipo = :tipo AND deleted_at IS NULL")
  suspend fun eventos(fecha: LocalDate, tipo: TipoEvento): Int

  @Query("SELECT COUNT(*) FROM intentos_reto WHERE aprobado = 1 AND ocurrido_en >= :desde AND ocurrido_en < :hasta")
  suspend fun retosAprobados(desde: Long, hasta: Long): Int

  @Query("SELECT COUNT(*) FROM eventos_strike WHERE fecha_logica = :fecha AND deleted_at IS NULL")
  suspend fun strikes(fecha: LocalDate): Int
}

@Dao
interface StrikeDao {
  @Query("SELECT * FROM eventos_strike WHERE fecha_logica = :fecha AND deleted_at IS NULL ORDER BY ocurrido_en, id")
  suspend fun delDia(fecha: LocalDate): List<StrikeEntity>

  @Query("SELECT * FROM eventos_strike WHERE id = :id") suspend fun porId(id: String): StrikeEntity?

  @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertar(strike: StrikeEntity)

  @Upsert suspend fun upsert(strike: StrikeEntity)
}
