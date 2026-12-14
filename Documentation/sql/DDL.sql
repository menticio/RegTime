-- =====================================================================
-- RegTime — Esquema local SQLite (referencia; la fuente es Room)
-- Convenciones: ver 05-modelo-de-datos.md
--   * IDs TEXT UUIDv7, timestamps INTEGER epoch ms UTC
--   * fecha_logica TEXT 'YYYY-MM-DD' (RN-07), horas de perfil TEXT 'HH:MM'
--   * Sync: version > synced_version => pendiente; deleted_at = borrado lógico
-- =====================================================================
PRAGMA foreign_keys = ON;
PRAGMA journal_mode = WAL;

CREATE TABLE perfiles_horarios (
  id TEXT PRIMARY KEY,
  nombre TEXT NOT NULL,
  dias_semana INTEGER NOT NULL DEFAULT 0
    CHECK (dias_semana BETWEEN 0 AND 127),        -- bitmask L=1 M=2 X=4 J=8 V=16 S=32 D=64
  es_predeterminado INTEGER NOT NULL DEFAULT 0 CHECK (es_predeterminado IN (0, 1)),
  hora_despertar TEXT NOT NULL,                   -- '04:00'
  hora_limite_noche TEXT NOT NULL CHECK (hora_limite_noche <= '23:00'),
  jornada_inicio TEXT,                            -- '08:00'; NULL = sin jornada (ej. fin de semana)
  jornada_fin TEXT,                               -- '17:00'
  ventana_ocio_inicio TEXT,
  ventana_ocio_fin TEXT,
  min_tareas INTEGER NOT NULL DEFAULT 3,
  max_tareas INTEGER NOT NULL DEFAULT 5,
  rigor_focus TEXT NOT NULL DEFAULT 'PAUSAR' CHECK (rigor_focus IN ('PAUSAR', 'REINICIAR')),
  intervalo_recordatorio_min INTEGER NOT NULL DEFAULT 45,
  duracion_concesion_min INTEGER NOT NULL DEFAULT 30,
  enfriamiento_min_strike3 INTEGER NOT NULL DEFAULT 30
    CHECK (enfriamiento_min_strike3 BETWEEN 20 AND 40),
  retos_ingles_habilitados INTEGER NOT NULL DEFAULT 1 CHECK (retos_ingles_habilitados IN (0, 1)),
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  version INTEGER NOT NULL DEFAULT 1,
  synced_version INTEGER NOT NULL DEFAULT 0,
  deleted_at INTEGER,
  CHECK (min_tareas >= 1 AND max_tareas >= min_tareas),
  CHECK ((jornada_inicio IS NULL) = (jornada_fin IS NULL))
);

CREATE TABLE zonas_contexto (
  id TEXT PRIMARY KEY,
  nombre TEXT NOT NULL,                           -- 'Casa', 'Empresa'
  tipo_contexto TEXT NOT NULL CHECK (tipo_contexto IN ('CASA', 'EMPRESA')),
  latitud REAL,
  longitud REAL,
  radio_metros INTEGER NOT NULL DEFAULT 150 CHECK (radio_metros >= 100),
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  version INTEGER NOT NULL DEFAULT 1,
  synced_version INTEGER NOT NULL DEFAULT 0,      -- no se sincroniza (privacidad); se conserva por uniformidad
  deleted_at INTEGER,
  CHECK ((latitud IS NULL) = (longitud IS NULL))
);

CREATE TABLE tareas_diarias (
  id TEXT PRIMARY KEY,
  fecha_logica TEXT NOT NULL,
  titulo TEXT NOT NULL,
  categoria TEXT NOT NULL CHECK (categoria IN ('EMPRESA', 'PROYECTO', 'HABITO')),
  tipo_validacion TEXT NOT NULL
    CHECK (tipo_validacion IN ('FOCUS_TIMER', 'FOTO', 'UBICACION', 'CONFIRMACION')),
  minutos_requeridos INTEGER,
  zona_requerida_id TEXT,
  apps_permitidas_json TEXT,                      -- ["com.android.chrome", ...] solo FOCUS_TIMER
  requerida_para_ocio INTEGER NOT NULL DEFAULT 0 CHECK (requerida_para_ocio IN (0, 1)),
  es_critica INTEGER NOT NULL DEFAULT 0 CHECK (es_critica IN (0, 1)),
  hora_limite INTEGER,                            -- epoch ms
  origen TEXT NOT NULL DEFAULT 'CHECKIN_NOCTURNO' CHECK (origen IN ('CHECKIN_NOCTURNO', 'AD_HOC')),
  estado TEXT NOT NULL DEFAULT 'PENDIENTE'
    CHECK (estado IN ('PENDIENTE', 'EN_PROGRESO', 'VERIFICADA',
                      'PENDIENTE_VALIDACION_TECNICA', 'POSPUESTA', 'VENCIDA')),
  evidencia_json TEXT,                            -- resultado de luz/ubicación; nunca imágenes
  nota_cierre TEXT,
  es_tardia INTEGER NOT NULL DEFAULT 0 CHECK (es_tardia IN (0, 1)),
  motivo_posposicion TEXT,
  completada_en INTEGER,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  version INTEGER NOT NULL DEFAULT 1,
  synced_version INTEGER NOT NULL DEFAULT 0,
  deleted_at INTEGER,
  FOREIGN KEY (zona_requerida_id) REFERENCES zonas_contexto(id),
  CHECK (tipo_validacion <> 'FOCUS_TIMER' OR minutos_requeridos > 0),
  CHECK (tipo_validacion <> 'UBICACION' OR zona_requerida_id IS NOT NULL),
  CHECK (estado <> 'POSPUESTA' OR requerida_para_ocio = 0)
);
CREATE INDEX idx_tareas_fecha_estado ON tareas_diarias (fecha_logica, estado);
CREATE INDEX idx_tareas_pendiente_sync ON tareas_diarias (id) WHERE version > synced_version;

CREATE TABLE sesiones_foco (
  id TEXT PRIMARY KEY,
  tarea_id TEXT NOT NULL,
  fecha_logica TEXT NOT NULL,
  estado TEXT NOT NULL DEFAULT 'ACTIVA'
    CHECK (estado IN ('ACTIVA', 'PAUSADA_POR_APP', 'LISTA_PARA_CIERRE',
                      'COMPLETADA', 'CANCELADA', 'ABANDONADA')),
  rigor_aplicado TEXT NOT NULL CHECK (rigor_aplicado IN ('PAUSAR', 'REINICIAR')),
  segundos_validos INTEGER NOT NULL DEFAULT 0,    -- caché; fuente = intervalos_foco
  interrupciones_app INTEGER NOT NULL DEFAULT 0,
  iniciado_en INTEGER NOT NULL,
  finalizado_en INTEGER,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  version INTEGER NOT NULL DEFAULT 1,
  synced_version INTEGER NOT NULL DEFAULT 0,
  deleted_at INTEGER,
  FOREIGN KEY (tarea_id) REFERENCES tareas_diarias(id)
);
CREATE INDEX idx_sesiones_tarea ON sesiones_foco (tarea_id);
-- Como máximo una sesión viva a la vez.
-- En la app (Room) este índice parcial no existe: Room rechaza en las migraciones los índices que no
-- declara. La invariante se garantiza en FocusSessionManager dentro de una transacción.
CREATE UNIQUE INDEX uq_sesion_viva ON sesiones_foco ((1))
  WHERE estado IN ('ACTIVA', 'PAUSADA_POR_APP', 'LISTA_PARA_CIERRE');

CREATE TABLE retos_ingles (
  id TEXT PRIMARY KEY,
  termino TEXT NOT NULL UNIQUE,
  significado_o_pista TEXT NOT NULL,
  ejemplo_contexto TEXT,
  nivel TEXT NOT NULL DEFAULT 'B1',
  modalidad_preferida TEXT NOT NULL DEFAULT 'ESCRITURA'
    CHECK (modalidad_preferida IN ('SELECCION', 'ESCRITURA', 'VOZ')),
  caja_leitner INTEGER NOT NULL DEFAULT 1 CHECK (caja_leitner BETWEEN 1 AND 5),
  proxima_practica_en INTEGER,
  aciertos INTEGER NOT NULL DEFAULT 0,
  intentos INTEGER NOT NULL DEFAULT 0,
  ultima_practica_en INTEGER,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  version INTEGER NOT NULL DEFAULT 1,
  synced_version INTEGER NOT NULL DEFAULT 0,
  deleted_at INTEGER
);
CREATE INDEX idx_retos_proxima ON retos_ingles (proxima_practica_en);

CREATE TABLE eventos_strike (
  id TEXT PRIMARY KEY,
  fecha_logica TEXT NOT NULL,
  ciclo INTEGER NOT NULL DEFAULT 1 CHECK (ciclo >= 1),
  numero_strike INTEGER NOT NULL CHECK (numero_strike BETWEEN 1 AND 3),
  package_name TEXT NOT NULL,
  puntuacion_modelo REAL NOT NULL,
  ocurrido_en INTEGER NOT NULL,
  alcance_bloqueo TEXT CHECK (alcance_bloqueo IN ('ENFRIAMIENTO', 'EXTENDIDO_DIA')),
  bloqueado_hasta INTEGER,                        -- pared (epoch ms)
  bloqueado_hasta_elapsed INTEGER,                -- monotónico
  boot_count INTEGER,
  reportado_falso_positivo INTEGER NOT NULL DEFAULT 0 CHECK (reportado_falso_positivo IN (0, 1)),
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  version INTEGER NOT NULL DEFAULT 1,
  synced_version INTEGER NOT NULL DEFAULT 0,
  deleted_at INTEGER,
  CHECK ((alcance_bloqueo IS NULL) = (bloqueado_hasta IS NULL))
);
CREATE INDEX idx_strikes_fecha ON eventos_strike (fecha_logica, ciclo);

-- =====================================================================
-- Tablas añadidas tras la auditoría pre-implementación
-- =====================================================================

CREATE TABLE override_perfil (
  fecha_logica TEXT PRIMARY KEY,
  perfil_id TEXT NOT NULL,
  motivo TEXT,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  version INTEGER NOT NULL DEFAULT 1,
  synced_version INTEGER NOT NULL DEFAULT 0,
  deleted_at INTEGER,
  FOREIGN KEY (perfil_id) REFERENCES perfiles_horarios(id)
);

CREATE TABLE zonas_wifi (
  zona_id TEXT NOT NULL,
  ssid TEXT NOT NULL,
  PRIMARY KEY (zona_id, ssid),
  FOREIGN KEY (zona_id) REFERENCES zonas_contexto(id) ON DELETE CASCADE
);

CREATE TABLE apps_clasificadas (
  package_name TEXT PRIMARY KEY,
  etiqueta TEXT NOT NULL,
  categoria TEXT NOT NULL
    CHECK (categoria IN ('ENTRETENIMIENTO', 'NEUTRA', 'TRABAJO', 'APRENDIZAJE')),
  es_riesgo_visual INTEGER NOT NULL DEFAULT 0 CHECK (es_riesgo_visual IN (0, 1)),
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  version INTEGER NOT NULL DEFAULT 1,
  synced_version INTEGER NOT NULL DEFAULT 0,
  deleted_at INTEGER
);

CREATE TABLE pasos_rutina (
  id TEXT PRIMARY KEY,
  perfil_id TEXT NOT NULL,
  orden INTEGER NOT NULL,
  nombre TEXT NOT NULL,
  tipo_validacion TEXT NOT NULL CHECK (tipo_validacion IN ('TEMPORIZADOR', 'FOTO', 'CONFIRMACION')),
  segundos_minimos INTEGER,
  activo INTEGER NOT NULL DEFAULT 1 CHECK (activo IN (0, 1)),
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  version INTEGER NOT NULL DEFAULT 1,
  synced_version INTEGER NOT NULL DEFAULT 0,
  deleted_at INTEGER,
  FOREIGN KEY (perfil_id) REFERENCES perfiles_horarios(id),
  CHECK (tipo_validacion <> 'TEMPORIZADOR' OR segundos_minimos > 0)
);
-- El orden es único solo entre pasos activos del perfil (los desactivados conservan su orden histórico).
-- En la app (Room) se garantiza en DiaService.guardarPasosRutina; la migración v1→v2 elimina el índice.
CREATE UNIQUE INDEX uq_pasos_orden_activo ON pasos_rutina (perfil_id, orden) WHERE activo = 1 AND deleted_at IS NULL;

CREATE TABLE registro_rutina (
  id TEXT PRIMARY KEY,
  fecha_logica TEXT NOT NULL,
  paso_id TEXT NOT NULL,
  estado TEXT NOT NULL DEFAULT 'PENDIENTE'
    CHECK (estado IN ('PENDIENTE', 'COMPLETADO', 'PENDIENTE_VALIDACION_TECNICA')),
  metodo_usado TEXT,
  motivo_alternativa TEXT,
  evidencia_json TEXT,                            -- ej. {"luminancia": 0.12}; nunca imágenes
  completado_en INTEGER,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  version INTEGER NOT NULL DEFAULT 1,
  synced_version INTEGER NOT NULL DEFAULT 0,
  deleted_at INTEGER,
  FOREIGN KEY (paso_id) REFERENCES pasos_rutina(id),
  UNIQUE (fecha_logica, paso_id)
);

CREATE TABLE checkins_nocturnos (
  fecha_logica_objetivo TEXT PRIMARY KEY,         -- día lógico para el que se planificó
  perfil_id TEXT NOT NULL,
  realizado_en INTEGER NOT NULL,
  a_tiempo INTEGER NOT NULL CHECK (a_tiempo IN (0, 1)),
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  version INTEGER NOT NULL DEFAULT 1,
  synced_version INTEGER NOT NULL DEFAULT 0,
  deleted_at INTEGER,
  FOREIGN KEY (perfil_id) REFERENCES perfiles_horarios(id)
);

CREATE TABLE intervalos_foco (
  id TEXT PRIMARY KEY,
  sesion_id TEXT NOT NULL,
  inicio_en INTEGER NOT NULL,
  fin_en INTEGER,
  inicio_elapsed INTEGER NOT NULL,
  fin_elapsed INTEGER,
  boot_count INTEGER NOT NULL,
  valido INTEGER NOT NULL DEFAULT 1 CHECK (valido IN (0, 1)),
  motivo_cierre TEXT CHECK (motivo_cierre IN ('APP_PROHIBIDA', 'PAUSA_USUARIO', 'CIERRE',
                                              'CANCELACION', 'REINICIO_PROCESO', 'REINICIO_RIGOR')),
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  version INTEGER NOT NULL DEFAULT 1,
  synced_version INTEGER NOT NULL DEFAULT 0,
  deleted_at INTEGER,
  FOREIGN KEY (sesion_id) REFERENCES sesiones_foco(id) ON DELETE CASCADE
);
CREATE INDEX idx_intervalos_sesion ON intervalos_foco (sesion_id);

CREATE TABLE recordatorios_obligacion (
  id TEXT PRIMARY KEY,
  tarea_id TEXT NOT NULL,
  mostrado_en INTEGER NOT NULL,
  respuesta TEXT CHECK (respuesta IN ('SI', 'AUN_NO', 'POSPONER', 'IGNORADO')),
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  version INTEGER NOT NULL DEFAULT 1,
  synced_version INTEGER NOT NULL DEFAULT 0,
  deleted_at INTEGER,
  FOREIGN KEY (tarea_id) REFERENCES tareas_diarias(id)
);
CREATE INDEX idx_recordatorios_tarea ON recordatorios_obligacion (tarea_id, mostrado_en);

CREATE TABLE concesiones_ocio (
  id TEXT PRIMARY KEY,
  fecha_logica TEXT NOT NULL,
  package_name TEXT,                              -- NULL = toda la categoría ENTRETENIMIENTO
  desde INTEGER NOT NULL,
  hasta INTEGER NOT NULL,
  hasta_elapsed INTEGER NOT NULL,
  boot_count INTEGER NOT NULL,
  origen TEXT NOT NULL CHECK (origen IN ('RETO', 'DIRECTA')),
  revocada_en INTEGER,                            -- anulada por una regla de mayor prioridad
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  version INTEGER NOT NULL DEFAULT 1,
  synced_version INTEGER NOT NULL DEFAULT 0,
  deleted_at INTEGER,
  CHECK (hasta > desde)
);
CREATE INDEX idx_concesiones_fecha ON concesiones_ocio (fecha_logica, hasta);

CREATE TABLE intentos_reto (
  id TEXT PRIMARY KEY,
  reto_id TEXT NOT NULL,
  ocurrido_en INTEGER NOT NULL,
  modalidad TEXT NOT NULL CHECK (modalidad IN ('SELECCION', 'ESCRITURA', 'VOZ')),
  respuesta_normalizada TEXT,
  aprobado INTEGER NOT NULL CHECK (aprobado IN (0, 1)),
  package_solicitado TEXT,                        -- NULL = práctica en tránsito
  concesion_id TEXT,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  version INTEGER NOT NULL DEFAULT 1,
  synced_version INTEGER NOT NULL DEFAULT 0,
  deleted_at INTEGER,
  FOREIGN KEY (reto_id) REFERENCES retos_ingles(id),
  FOREIGN KEY (concesion_id) REFERENCES concesiones_ocio(id),
  CHECK (concesion_id IS NULL OR aprobado = 1)
);
CREATE INDEX idx_intentos_reto ON intentos_reto (reto_id, ocurrido_en);

CREATE TABLE eventos_auditoria (
  id TEXT PRIMARY KEY,
  ocurrido_en INTEGER NOT NULL,
  fecha_logica TEXT NOT NULL,
  tipo TEXT NOT NULL
    CHECK (tipo IN ('TAREA', 'SESION_FOCO', 'RUTINA', 'CONTEXTO', 'STRIKE', 'CONCESION',
                    'PERFIL', 'PERMISO', 'MANIPULACION', 'RELOJ', 'BLOQUEO')),
  entidad TEXT,
  entidad_id TEXT,
  de_estado TEXT,
  a_estado TEXT,
  motivo TEXT,
  payload_json TEXT,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  version INTEGER NOT NULL DEFAULT 1,
  synced_version INTEGER NOT NULL DEFAULT 0,
  deleted_at INTEGER
);
CREATE INDEX idx_auditoria_fecha_tipo ON eventos_auditoria (fecha_logica, tipo);

CREATE TABLE resumen_jornada (
  fecha_logica TEXT PRIMARY KEY,
  perfil_id TEXT NOT NULL,
  checkin_a_tiempo INTEGER NOT NULL CHECK (checkin_a_tiempo IN (0, 1)),
  modo_estricto INTEGER NOT NULL CHECK (modo_estricto IN (0, 1)),
  rutina_ok INTEGER NOT NULL CHECK (rutina_ok IN (0, 1)),
  tareas_verificadas INTEGER NOT NULL,
  tareas_totales INTEGER NOT NULL,
  minutos_foco INTEGER NOT NULL,
  retos_aprobados INTEGER NOT NULL,
  strikes INTEGER NOT NULL,
  manipulaciones INTEGER NOT NULL,
  minutos_entretenimiento INTEGER,                -- de UsageStatsManager, si hay permiso
  cerrado_en INTEGER NOT NULL,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  version INTEGER NOT NULL DEFAULT 1,
  synced_version INTEGER NOT NULL DEFAULT 0,
  deleted_at INTEGER,
  FOREIGN KEY (perfil_id) REFERENCES perfiles_horarios(id)
);
