package com.regtime.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.regtime.data.db.entities.AppClasificadaEntity
import com.regtime.data.db.entities.CheckinNocturnoEntity
import com.regtime.data.db.entities.ConcesionEntity
import com.regtime.data.db.entities.EventoAuditoriaEntity
import com.regtime.data.db.entities.OverridePerfilEntity
import com.regtime.data.db.entities.PasoRutinaEntity
import com.regtime.data.db.entities.PerfilEntity
import com.regtime.data.db.entities.RegistroRutinaEntity
import com.regtime.data.db.entities.TareaEntity
import com.regtime.data.db.entities.TipoEvento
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
}

@Dao
interface AppClasificadaDao {
  @Query("SELECT * FROM apps_clasificadas WHERE deleted_at IS NULL") suspend fun todas(): List<AppClasificadaEntity>

  @Upsert suspend fun upsertAll(apps: List<AppClasificadaEntity>)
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
}
