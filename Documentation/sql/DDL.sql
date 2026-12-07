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
  CHECK (min_tareas >= 1 AND max_tareas >= min_tareas)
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
-- Como máximo una sesión viva a la vez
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
