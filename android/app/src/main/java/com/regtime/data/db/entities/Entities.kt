package com.regtime.data.db.entities

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.regtime.domain.gatekeeper.CategoriaApp
import com.regtime.domain.gatekeeper.EstadoPaso
import com.regtime.domain.gatekeeper.EstadoTarea
import java.time.LocalDate
import java.time.LocalTime

// Esquema v1 (Fase 1). Referencia: Documentation/sql/DDL.sql. Las restricciones CHECK del DDL se
// validan en los repositorios: Room no permite declararlas.

@Entity(tableName = "perfiles_horarios")
data class PerfilEntity(
    @PrimaryKey val id: String,
    val nombre: String,
    @ColumnInfo(name = "dias_semana") val diasSemana: Int,
    @ColumnInfo(name = "es_predeterminado") val esPredeterminado: Boolean = false,
    @ColumnInfo(name = "hora_despertar") val horaDespertar: LocalTime,
    @ColumnInfo(name = "hora_limite_noche") val horaLimiteNoche: LocalTime,
    @ColumnInfo(name = "jornada_inicio") val jornadaInicio: LocalTime? = null,
    @ColumnInfo(name = "jornada_fin") val jornadaFin: LocalTime? = null,
    @ColumnInfo(name = "ventana_ocio_inicio") val ventanaOcioInicio: LocalTime? = null,
    @ColumnInfo(name = "ventana_ocio_fin") val ventanaOcioFin: LocalTime? = null,
    @ColumnInfo(name = "min_tareas") val minTareas: Int = 3,
    @ColumnInfo(name = "max_tareas") val maxTareas: Int = 5,
    @ColumnInfo(name = "rigor_focus") val rigorFocus: RigorFocus = RigorFocus.PAUSAR,
    @ColumnInfo(name = "intervalo_recordatorio_min") val intervaloRecordatorioMin: Int = 45,
    @ColumnInfo(name = "duracion_concesion_min") val duracionConcesionMin: Int = 30,
    @ColumnInfo(name = "enfriamiento_min_strike3") val enfriamientoMinStrike3: Int = 30,
    @ColumnInfo(name = "retos_ingles_habilitados") val retosInglesHabilitados: Boolean = false,
    @Embedded val sync: SyncMeta,
)

@Entity(
    tableName = "override_perfil",
    foreignKeys = [ForeignKey(entity = PerfilEntity::class, parentColumns = ["id"], childColumns = ["perfil_id"])],
    indices = [Index("perfil_id")],
)
data class OverridePerfilEntity(
    @PrimaryKey @ColumnInfo(name = "fecha_logica") val fechaLogica: LocalDate,
    @ColumnInfo(name = "perfil_id") val perfilId: String,
    val motivo: String? = null,
    @Embedded val sync: SyncMeta,
)

@Entity(tableName = "zonas_contexto")
data class ZonaEntity(
    @PrimaryKey val id: String,
    val nombre: String,
    @ColumnInfo(name = "tipo_contexto") val tipoContexto: TipoContextoZona,
    val latitud: Double? = null,
    val longitud: Double? = null,
    @ColumnInfo(name = "radio_metros", defaultValue = "150") val radioMetros: Int = 150,
    @Embedded val sync: SyncMeta,
)

@Entity(tableName = "apps_clasificadas")
data class AppClasificadaEntity(
    @PrimaryKey @ColumnInfo(name = "package_name") val packageName: String,
    val etiqueta: String,
    val categoria: CategoriaApp,
    @ColumnInfo(name = "es_riesgo_visual") val esRiesgoVisual: Boolean = false,
    @Embedded val sync: SyncMeta,
)

@Entity(
    tableName = "pasos_rutina",
    foreignKeys = [ForeignKey(entity = PerfilEntity::class, parentColumns = ["id"], childColumns = ["perfil_id"])],
    // El orden solo es único entre pasos activos: se valida en DiaService (SQLite no admite ese índice en Room).
    indices = [Index(value = ["perfil_id", "orden"])],
)
data class PasoRutinaEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "perfil_id") val perfilId: String,
    val orden: Int,
    val nombre: String,
    @ColumnInfo(name = "tipo_validacion") val tipoValidacion: TipoValidacionPaso,
    @ColumnInfo(name = "segundos_minimos") val segundosMinimos: Int? = null,
    val activo: Boolean = true,
    @Embedded val sync: SyncMeta,
)

@Entity(
    tableName = "registro_rutina",
    foreignKeys = [ForeignKey(entity = PasoRutinaEntity::class, parentColumns = ["id"], childColumns = ["paso_id"])],
    indices = [Index(value = ["fecha_logica", "paso_id"], unique = true), Index("paso_id")],
)
data class RegistroRutinaEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "fecha_logica") val fechaLogica: LocalDate,
    @ColumnInfo(name = "paso_id") val pasoId: String,
    val estado: EstadoPaso = EstadoPaso.PENDIENTE,
    @ColumnInfo(name = "metodo_usado") val metodoUsado: String? = null,
    @ColumnInfo(name = "motivo_alternativa") val motivoAlternativa: String? = null,
    @ColumnInfo(name = "evidencia_json") val evidenciaJson: String? = null,
    @ColumnInfo(name = "completado_en") val completadoEn: Long? = null,
    @Embedded val sync: SyncMeta,
)

@Entity(
    tableName = "checkins_nocturnos",
    foreignKeys = [ForeignKey(entity = PerfilEntity::class, parentColumns = ["id"], childColumns = ["perfil_id"])],
    indices = [Index("perfil_id")],
)
data class CheckinNocturnoEntity(
    @PrimaryKey @ColumnInfo(name = "fecha_logica_objetivo") val fechaLogicaObjetivo: LocalDate,
    @ColumnInfo(name = "perfil_id") val perfilId: String,
    @ColumnInfo(name = "realizado_en") val realizadoEn: Long,
    @ColumnInfo(name = "a_tiempo") val aTiempo: Boolean,
    @Embedded val sync: SyncMeta,
)

@Entity(
    tableName = "tareas_diarias",
    foreignKeys =
        [ForeignKey(entity = ZonaEntity::class, parentColumns = ["id"], childColumns = ["zona_requerida_id"])],
    indices = [Index(value = ["fecha_logica", "estado"]), Index("zona_requerida_id")],
)
data class TareaEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "fecha_logica") val fechaLogica: LocalDate,
    val titulo: String,
    val categoria: CategoriaTarea,
    @ColumnInfo(name = "tipo_validacion") val tipoValidacion: TipoValidacion,
    @ColumnInfo(name = "minutos_requeridos") val minutosRequeridos: Int? = null,
    @ColumnInfo(name = "zona_requerida_id") val zonaRequeridaId: String? = null,
    @ColumnInfo(name = "apps_permitidas_json") val appsPermitidasJson: String? = null,
    @ColumnInfo(name = "requerida_para_ocio") val requeridaParaOcio: Boolean = false,
    @ColumnInfo(name = "es_critica") val esCritica: Boolean = false,
    @ColumnInfo(name = "hora_limite") val horaLimite: Long? = null,
    val origen: OrigenTarea = OrigenTarea.CHECKIN_NOCTURNO,
    val estado: EstadoTarea = EstadoTarea.PENDIENTE,
    @ColumnInfo(name = "evidencia_json") val evidenciaJson: String? = null,
    @ColumnInfo(name = "nota_cierre") val notaCierre: String? = null,
    @ColumnInfo(name = "es_tardia") val esTardia: Boolean = false,
    @ColumnInfo(name = "motivo_posposicion") val motivoPosposicion: String? = null,
    @ColumnInfo(name = "completada_en") val completadaEn: Long? = null,
    @Embedded val sync: SyncMeta,
)

@Entity(tableName = "concesiones_ocio", indices = [Index(value = ["fecha_logica", "hasta"])])
data class ConcesionEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "fecha_logica") val fechaLogica: LocalDate,
    @ColumnInfo(name = "package_name") val packageName: String? = null,
    val desde: Long,
    val hasta: Long,
    @ColumnInfo(name = "hasta_elapsed") val hastaElapsed: Long,
    @ColumnInfo(name = "boot_count") val bootCount: Int,
    val origen: OrigenConcesion,
    @ColumnInfo(name = "revocada_en") val revocadaEn: Long? = null,
    @Embedded val sync: SyncMeta,
)

@Entity(tableName = "eventos_auditoria", indices = [Index(value = ["fecha_logica", "tipo"])])
data class EventoAuditoriaEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "ocurrido_en") val ocurridoEn: Long,
    @ColumnInfo(name = "fecha_logica") val fechaLogica: LocalDate,
    val tipo: TipoEvento,
    val entidad: String? = null,
    @ColumnInfo(name = "entidad_id") val entidadId: String? = null,
    @ColumnInfo(name = "de_estado") val deEstado: String? = null,
    @ColumnInfo(name = "a_estado") val aEstado: String? = null,
    val motivo: String? = null,
    @ColumnInfo(name = "payload_json") val payloadJson: String? = null,
    @Embedded val sync: SyncMeta,
)
