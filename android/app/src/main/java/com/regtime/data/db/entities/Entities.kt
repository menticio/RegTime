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

// ---------- Esquema v2 (Fase 2) ----------

@Entity(
    tableName = "sesiones_foco",
    foreignKeys = [ForeignKey(entity = TareaEntity::class, parentColumns = ["id"], childColumns = ["tarea_id"])],
    // "Una sola sesión viva" (uq_sesion_viva) se garantiza en FocusSessionManager dentro de una transacción.
    indices = [Index(value = ["tarea_id"], name = "idx_sesiones_tarea")],
)
data class SesionFocoEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "tarea_id") val tareaId: String,
    @ColumnInfo(name = "fecha_logica") val fechaLogica: LocalDate,
    @ColumnInfo(defaultValue = "ACTIVA") val estado: EstadoSesion = EstadoSesion.ACTIVA,
    @ColumnInfo(name = "rigor_aplicado") val rigorAplicado: RigorFocus,
    /** Caché derivada; la fuente son los intervalos. */
    @ColumnInfo(name = "segundos_validos", defaultValue = "0") val segundosValidos: Long = 0,
    @ColumnInfo(name = "interrupciones_app", defaultValue = "0") val interrupcionesApp: Int = 0,
    @ColumnInfo(name = "iniciado_en") val iniciadoEn: Long,
    @ColumnInfo(name = "finalizado_en") val finalizadoEn: Long? = null,
    @Embedded val sync: SyncMeta,
)

@Entity(
    tableName = "intervalos_foco",
    foreignKeys =
        [
            ForeignKey(
                entity = SesionFocoEntity::class,
                parentColumns = ["id"],
                childColumns = ["sesion_id"],
                onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["sesion_id"], name = "idx_intervalos_sesion")],
)
data class IntervaloFocoEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "sesion_id") val sesionId: String,
    @ColumnInfo(name = "inicio_en") val inicioEn: Long,
    @ColumnInfo(name = "fin_en") val finEn: Long? = null,
    @ColumnInfo(name = "inicio_elapsed") val inicioElapsed: Long,
    @ColumnInfo(name = "fin_elapsed") val finElapsed: Long? = null,
    @ColumnInfo(name = "boot_count") val bootCount: Int,
    @ColumnInfo(defaultValue = "1") val valido: Boolean = true,
    @ColumnInfo(name = "motivo_cierre") val motivoCierre: MotivoCierreIntervalo? = null,
    @Embedded val sync: SyncMeta,
)

@Entity(
    tableName = "recordatorios_obligacion",
    foreignKeys = [ForeignKey(entity = TareaEntity::class, parentColumns = ["id"], childColumns = ["tarea_id"])],
    indices = [Index(value = ["tarea_id", "mostrado_en"], name = "idx_recordatorios_tarea")],
)
data class RecordatorioEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "tarea_id") val tareaId: String,
    @ColumnInfo(name = "mostrado_en") val mostradoEn: Long,
    val respuesta: RespuestaRecordatorio? = null,
    @Embedded val sync: SyncMeta,
)

// ---------- Esquema v3 (Fase 3) ----------

/** Redes Wi-Fi de una zona (varias por zona). No se sincroniza (privacidad de ubicación). */
@Entity(
    tableName = "zonas_wifi",
    primaryKeys = ["zona_id", "ssid"],
    foreignKeys =
        [
            ForeignKey(
                entity = ZonaEntity::class,
                parentColumns = ["id"],
                childColumns = ["zona_id"],
                onDelete = ForeignKey.CASCADE)],
)
data class ZonaWifiEntity(
    @ColumnInfo(name = "zona_id") val zonaId: String,
    val ssid: String,
)

// ---------- Esquema v4 (Fase 4) ----------

/** Banco de vocabulario con su progreso Leitner (CU-08). El término es único: la semilla se fusiona por él. */
@Entity(
    tableName = "retos_ingles",
    indices = [Index(value = ["termino"], unique = true), Index(value = ["proxima_practica_en"], name = "idx_retos_proxima")],
)
data class RetoInglesEntity(
    @PrimaryKey val id: String,
    val termino: String,
    @ColumnInfo(name = "significado_o_pista") val significado: String,
    @ColumnInfo(name = "ejemplo_contexto") val ejemplo: String? = null,
    @ColumnInfo(defaultValue = "'B1'") val nivel: String = "B1",
    @ColumnInfo(name = "modalidad_preferida", defaultValue = "'ESCRITURA'")
    val modalidadPreferida: ModalidadReto = ModalidadReto.ESCRITURA,
    @ColumnInfo(name = "caja_leitner", defaultValue = "1") val caja: Int = 1,
    /** null = término nuevo, aún no practicado. */
    @ColumnInfo(name = "proxima_practica_en") val proximaPracticaEn: Long? = null,
    @ColumnInfo(defaultValue = "0") val aciertos: Int = 0,
    @ColumnInfo(defaultValue = "0") val intentos: Int = 0,
    @ColumnInfo(name = "ultima_practica_en") val ultimaPracticaEn: Long? = null,
    @Embedded val sync: SyncMeta,
)

/** Historial de respuestas (CU-10). concesion_id solo si el intento aprobó y generó concesión. */
@Entity(
    tableName = "intentos_reto",
    foreignKeys =
        [
            ForeignKey(entity = RetoInglesEntity::class, parentColumns = ["id"], childColumns = ["reto_id"]),
            ForeignKey(entity = ConcesionEntity::class, parentColumns = ["id"], childColumns = ["concesion_id"]),
        ],
    indices = [Index(value = ["reto_id", "ocurrido_en"], name = "idx_intentos_reto"), Index("concesion_id")],
)
data class IntentoRetoEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "reto_id") val retoId: String,
    @ColumnInfo(name = "ocurrido_en") val ocurridoEn: Long,
    val modalidad: ModalidadReto,
    @ColumnInfo(name = "respuesta_normalizada") val respuestaNormalizada: String?,
    val aprobado: Boolean,
    /** null = práctica (sin app que desbloquear). */
    @ColumnInfo(name = "package_solicitado") val packageSolicitado: String?,
    @ColumnInfo(name = "concesion_id") val concesionId: String? = null,
    @Embedded val sync: SyncMeta,
)

// ---------- Esquema v5 (Fase 5) ----------

/** Snapshot de cierre del día lógico (CU-10). No es fuente de verdad en vivo: se calcula al cerrar el día. */
@Entity(
    tableName = "resumen_jornada",
    foreignKeys = [ForeignKey(entity = PerfilEntity::class, parentColumns = ["id"], childColumns = ["perfil_id"])],
    indices = [Index("perfil_id")],
)
data class ResumenJornadaEntity(
    @PrimaryKey @ColumnInfo(name = "fecha_logica") val fechaLogica: LocalDate,
    @ColumnInfo(name = "perfil_id") val perfilId: String,
    @ColumnInfo(name = "checkin_a_tiempo") val checkinATiempo: Boolean,
    @ColumnInfo(name = "modo_estricto") val modoEstricto: Boolean,
    @ColumnInfo(name = "rutina_ok") val rutinaOk: Boolean,
    @ColumnInfo(name = "tareas_verificadas") val tareasVerificadas: Int,
    @ColumnInfo(name = "tareas_totales") val tareasTotales: Int,
    @ColumnInfo(name = "minutos_foco") val minutosFoco: Int,
    @ColumnInfo(name = "retos_aprobados") val retosAprobados: Int,
    val strikes: Int,
    val manipulaciones: Int,
    /** Minutos en apps de ocio según las estadísticas de uso del SO; null sin ese permiso. */
    @ColumnInfo(name = "minutos_entretenimiento") val minutosEntretenimiento: Int?,
    @ColumnInfo(name = "cerrado_en") val cerradoEn: Long,
    @Embedded val sync: SyncMeta,
)

// ---------- Esquema v6 (Fase 6) ----------

/**
 * Strike por contenido explícito (CU-09, RN-04). Solo el evento estructurado: la captura nunca se
 * guarda. alcance_bloqueo NULL = advertencia; si no, bloquea hasta bloqueado_hasta (pared y monotónico).
 */
@Entity(tableName = "eventos_strike", indices = [Index(value = ["fecha_logica", "ciclo"], name = "idx_strikes_fecha")])
data class StrikeEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "fecha_logica") val fechaLogica: LocalDate,
    @ColumnInfo(defaultValue = "1") val ciclo: Int,
    @ColumnInfo(name = "numero_strike") val numero: Int,
    @ColumnInfo(name = "package_name") val packageName: String,
    @ColumnInfo(name = "puntuacion_modelo") val puntuacion: Double,
    @ColumnInfo(name = "ocurrido_en") val ocurridoEn: Long,
    @ColumnInfo(name = "alcance_bloqueo") val alcance: AlcanceBloqueo? = null,
    @ColumnInfo(name = "bloqueado_hasta") val bloqueadoHasta: Long? = null,
    @ColumnInfo(name = "bloqueado_hasta_elapsed") val bloqueadoHastaElapsed: Long? = null,
    @ColumnInfo(name = "boot_count") val bootCount: Int? = null,
    @ColumnInfo(name = "reportado_falso_positivo", defaultValue = "0") val falsoPositivo: Boolean = false,
    @Embedded val sync: SyncMeta,
)
