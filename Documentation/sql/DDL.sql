CREATE TABLE perfiles_horarios (
  id TEXT PRIMARY KEY,
  nombre TEXT NOT NULL,
  es_activo INTEGER NOT NULL DEFAULT 0,
  hora_despertar TEXT NOT NULL,         -- ej. '04:00'
  hora_limite_noche TEXT NOT NULL,      -- ej. '23:00'
  ventana_ocio_inicio TEXT,
  ventana_ocio_fin TEXT,
  enfriamiento_min_strike3 INTEGER NOT NULL DEFAULT 30, -- rango 20 a 40 min
  updated_at TEXT NOT NULL,
  synced INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE zonas_contexto (
  id TEXT PRIMARY KEY,
  nombre TEXT NOT NULL,                 -- 'Casa', 'Empresa'
  tipo_contexto TEXT NOT NULL,          -- 'CASA', 'EMPRESA', 'TRANSITO'
  latitud REAL,
  longitud REAL,
  radio_metros INTEGER DEFAULT 150,
  wifi_ssid TEXT,
  updated_at TEXT NOT NULL,
  synced INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE tareas_diarias (
  id TEXT PRIMARY KEY,
  fecha_objetivo TEXT NOT NULL,         -- 'YYYY-MM-DD'
  titulo TEXT NOT NULL,
  categoria TEXT NOT NULL,              -- 'EMPRESA', 'PROYECTO', 'HABITO'
  tipo_validacion TEXT NOT NULL,        -- 'FOCUS_TIMER', 'FOTO_LUZ', 'UBICACION', 'CONFIRMACION'
  minutos_requeridos INTEGER DEFAULT 0,
  zona_requerida_id TEXT,
  estado TEXT NOT NULL DEFAULT 'PENDIENTE', -- 'PENDIENTE', 'EN_PROGRESO', 'VERIFICADA', 'POSPUESTA'
  completada_en TEXT,
  updated_at TEXT NOT NULL,
  synced INTEGER NOT NULL DEFAULT 0,
  FOREIGN KEY (zona_requerida_id) REFERENCES zonas_contexto(id)
);

CREATE TABLE sesiones_foco (
  id TEXT PRIMARY KEY,
  tarea_id TEXT NOT NULL,
  iniciado_en TEXT NOT NULL,
  finalizado_en TEXT,
  segundos_validos INTEGER NOT NULL DEFAULT 0,
  interrupciones_app INTEGER NOT NULL DEFAULT 0,
  estado TEXT NOT NULL DEFAULT 'ACTIVA', -- 'ACTIVA', 'COMPLETADA', 'CANCELADA'
  synced INTEGER NOT NULL DEFAULT 0,
  FOREIGN KEY (tarea_id) REFERENCES tareas_diarias(id)
);

CREATE TABLE retos_ingles (
  id TEXT PRIMARY KEY,
  termino TEXT NOT NULL,
  significado_o_pista TEXT NOT NULL,
  ejemplo_contexto TEXT,
  modalidad_preferida TEXT NOT NULL DEFAULT 'ESCRITURA', -- 'VOZ', 'ESCRITURA', 'CONTEXTO'
  aciertos INTEGER NOT NULL DEFAULT 0,
  intentos INTEGER NOT NULL DEFAULT 0,
  ultima_practica_en TEXT,
  synced INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE eventos_strike (
  id TEXT PRIMARY KEY,
  ocurrido_en TEXT NOT NULL,
  package_name TEXT NOT NULL,
  numero_strike INTEGER NOT NULL,       -- 1, 2 o 3
  bloqueado_hasta TEXT,                 -- aplica cuando numero_strike = 3 (20 a 40 min)
  synced INTEGER NOT NULL DEFAULT 0
);