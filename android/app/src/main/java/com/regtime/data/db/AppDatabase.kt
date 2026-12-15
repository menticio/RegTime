package com.regtime.data.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.AutoMigrationSpec
import androidx.sqlite.db.SupportSQLiteDatabase
import com.regtime.data.db.dao.AppClasificadaDao
import com.regtime.data.db.dao.AuditoriaDao
import com.regtime.data.db.dao.CheckinDao
import com.regtime.data.db.dao.ConcesionDao
import com.regtime.data.db.dao.FocusDao
import com.regtime.data.db.dao.PerfilDao
import com.regtime.data.db.dao.RecordatorioDao
import com.regtime.data.db.dao.ResumenDao
import com.regtime.data.db.dao.RetoDao
import com.regtime.data.db.dao.RutinaDao
import com.regtime.data.db.dao.StrikeDao
import com.regtime.data.db.dao.TareaDao
import com.regtime.data.db.dao.ZonaDao
import com.regtime.data.db.entities.AppClasificadaEntity
import com.regtime.data.db.entities.CheckinNocturnoEntity
import com.regtime.data.db.entities.ConcesionEntity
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
import com.regtime.data.db.entities.ZonaEntity
import com.regtime.data.db.entities.ZonaWifiEntity

/**
 * v1 → v2. Room valida en cada migración los índices de cada tabla contra las entidades y rechaza
 * los que no declara: el índice parcial uq_pasos_orden_activo que creaba la v1 rompería la
 * actualización. Se elimina; las invariantes de los índices parciales del DDL (orden único entre
 * pasos activos, una sola sesión de foco viva) se garantizan en código dentro de transacciones.
 */
class Migracion1a2 : AutoMigrationSpec {
  override fun onPostMigrate(db: SupportSQLiteDatabase) {
    db.execSQL("DROP INDEX IF EXISTS uq_pasos_orden_activo")
  }
}

/**
 * Fuente de verdad local (ADR-002). Kotlin es el único escritor. WAL y claves foráneas activas.
 * Cada cambio de esquema = nueva versión + migración + JSON exportado en app/schemas.
 */
@Database(
    version = 6,
    exportSchema = true,
    // v2 (Fase 2) a v6 (Fase 6): solo tablas nuevas, sin cambios en las existentes.
    autoMigrations =
        [
            AutoMigration(from = 1, to = 2, spec = Migracion1a2::class),
            AutoMigration(from = 2, to = 3),
            AutoMigration(from = 3, to = 4),
            AutoMigration(from = 4, to = 5),
            AutoMigration(from = 5, to = 6),
        ],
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
            SesionFocoEntity::class,
            IntervaloFocoEntity::class,
            RecordatorioEntity::class,
            ZonaWifiEntity::class,
            RetoInglesEntity::class,
            IntentoRetoEntity::class,
            ResumenJornadaEntity::class,
            StrikeEntity::class,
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

  abstract fun focus(): FocusDao

  abstract fun recordatorios(): RecordatorioDao

  abstract fun zonas(): ZonaDao

  abstract fun retos(): RetoDao

  abstract fun resumenes(): ResumenDao

  abstract fun strikes(): StrikeDao

  companion object {
    private const val NOMBRE = "regtime.db"

    @Volatile private var instancia: AppDatabase? = null

    fun get(context: Context): AppDatabase =
        instancia
            ?: synchronized(this) {
              instancia
                  ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, NOMBRE)
                      .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                      .build()
                      .also { instancia = it }
            }
  }
}
