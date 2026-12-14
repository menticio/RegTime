package com.regtime.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase
import com.regtime.data.db.dao.AppClasificadaDao
import com.regtime.data.db.dao.AuditoriaDao
import com.regtime.data.db.dao.CheckinDao
import com.regtime.data.db.dao.ConcesionDao
import com.regtime.data.db.dao.PerfilDao
import com.regtime.data.db.dao.RutinaDao
import com.regtime.data.db.dao.TareaDao
import com.regtime.data.db.entities.AppClasificadaEntity
import com.regtime.data.db.entities.CheckinNocturnoEntity
import com.regtime.data.db.entities.ConcesionEntity
import com.regtime.data.db.entities.EventoAuditoriaEntity
import com.regtime.data.db.entities.OverridePerfilEntity
import com.regtime.data.db.entities.PasoRutinaEntity
import com.regtime.data.db.entities.PerfilEntity
import com.regtime.data.db.entities.RegistroRutinaEntity
import com.regtime.data.db.entities.TareaEntity
import com.regtime.data.db.entities.ZonaEntity

/** Índices parciales del DDL que Room no sabe declarar. */
private object IndicesParciales : RoomDatabase.Callback() {
  override fun onCreate(db: SupportSQLiteDatabase) {
    db.execSQL(
        "CREATE UNIQUE INDEX IF NOT EXISTS uq_pasos_orden_activo ON pasos_rutina (perfil_id, orden) " +
            "WHERE activo = 1 AND deleted_at IS NULL")
  }
}

/**
 * Fuente de verdad local (ADR-002). Kotlin es el único escritor. WAL y claves foráneas activas.
 * Cada cambio de esquema = nueva versión + migración + JSON exportado en app/schemas.
 */
@Database(
    version = 1,
    exportSchema = true,
    entities =
        [
            PerfilEntity::class,
            OverridePerfilEntity::class,
            ZonaEntity::class,
            AppClasificadaEntity::class,
            PasoRutinaEntity::class,
            RegistroRutinaEntity::class,
            CheckinNocturnoEntity::class,
            TareaEntity::class,
            ConcesionEntity::class,
            EventoAuditoriaEntity::class,
        ],
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
  abstract fun perfiles(): PerfilDao

  abstract fun apps(): AppClasificadaDao

  abstract fun rutina(): RutinaDao

  abstract fun checkins(): CheckinDao

  abstract fun tareas(): TareaDao

  abstract fun concesiones(): ConcesionDao

  abstract fun auditoria(): AuditoriaDao

  companion object {
    private const val NOMBRE = "regtime.db"

    @Volatile private var instancia: AppDatabase? = null

    fun get(context: Context): AppDatabase =
        instancia
            ?: synchronized(this) {
              instancia
                  ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, NOMBRE)
                      .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                      .addCallback(IndicesParciales)
                      .build()
                      .also { instancia = it }
            }
  }
}
