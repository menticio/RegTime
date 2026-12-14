# Modelo de Datos

> DDL de referencia: `sql/DDL.sql`. En la implementación, el esquema lo define Room (con `exportSchema = true`) y el DDL se verifica contra el esquema exportado.

## 1. Convenciones
- **IDs:** `TEXT` UUIDv7 generados en el dispositivo (ordenables por tiempo, sin colisiones al sincronizar).
- **Timestamps:** `INTEGER` epoch ms UTC (`*_en`). Las duraciones críticas guardan además el reloj monotónico (`*_elapsed`) y el `boot_count` del arranque (RNF-09).
- **Día lógico:** `fecha_logica TEXT 'YYYY-MM-DD'` calculado al escribir según RN-07; indexado.
- **Horas del perfil:** `TEXT 'HH:MM'` (hora local de pared).
- **Columnas de sincronización** (todas las tablas sincronizables): `created_at`, `updated_at`, `version`, `synced_version`, `deleted_at`. Pendiente de subir ⇔ `version > synced_version`.
- **Enums:** `TEXT` con `CHECK (... IN (...))`.
- **Configuración SQLite:** `PRAGMA foreign_keys = ON`, `journal_mode = WAL`.

## 2. Entidades

| Entidad | Propósito | Datos principales |
|---|---|---|
| `perfiles_horarios` | Perfiles híbridos | nombre, `dias_semana` (bitmask L=1…D=64), `es_predeterminado`, hora despertar, hora límite noche, jornada (inicio/fin, opcional), ventana de ocio, `min_tareas`/`max_tareas`, `rigor_focus`, `intervalo_recordatorio_min`, `duracion_concesion_min`, `enfriamiento_min_strike3` (20–40), `retos_ingles_habilitados` |
| `override_perfil` | Perfil forzado para un día lógico (CU-01 FA-01) | `fecha_logica` (PK), perfil, motivo |
| `zonas_contexto` | Zonas `CASA` / `EMPRESA` | nombre, tipo, latitud, longitud, radio |
| `zonas_wifi` | Redes asociadas a una zona (varias por zona) | zona, ssid |
| `apps_clasificadas` | Catálogo de apps | `package_name` (PK), etiqueta, categoría (`ENTRETENIMIENTO`, `NEUTRA`, `TRABAJO`, `APRENDIZAJE`), `es_riesgo_visual` |
| `pasos_rutina` | Plantilla de la rutina matutina | perfil, orden, nombre, tipo de validación, segundos mínimos, activo |
| `registro_rutina` | Cumplimiento de cada paso por día | día lógico, paso, estado, método usado, motivo de alternativa |
| `checkins_nocturnos` | Constancia de que el check-in se hizo y cuándo | `fecha_logica_objetivo` (PK), realizado_en, a_tiempo |
| `tareas_diarias` | Prioridades nocturnas y obligaciones ad-hoc | día lógico, título, categoría, tipo de validación, `minutos_requeridos`, zona requerida, `apps_permitidas_json`, `requerida_para_ocio`, `es_critica`, `hora_limite`, `origen`, estado, `evidencia_json`, `nota_cierre`, `es_tardia` |
| `sesiones_foco` | Sesión de Focus Timer | tarea, día lógico, estado, `segundos_validos` (caché derivada), `interrupciones_app`, rigor aplicado |
| `intervalos_foco` | Intervalos de tiempo de una sesión (fuente del acumulado) | sesión, inicio/fin (pared y monotónico), `boot_count`, válido, motivo de cierre |
| `recordatorios_obligacion` | Historial de avisos de CU-06 (anti-fatiga) | tarea, mostrado_en, respuesta |
| `retos_ingles` | Banco de vocabulario y progreso | término, significado/pista, ejemplo, nivel, caja Leitner, próxima práctica, aciertos, intentos |
| `intentos_reto` | Historial de respuestas | reto, modalidad, respuesta normalizada, aprobado, paquete solicitado, concesión generada |
| `concesiones_ocio` | Permiso temporal de entretenimiento | día lógico, paquete (NULL = todos), desde, hasta (pared y monotónico), origen (`RETO`, `DIRECTA`) |
| `eventos_strike` | Detecciones de contenido explícito | día lógico, ciclo, número de strike, paquete, puntuación del modelo, `bloqueado_hasta` (pared y monotónico), alcance, falso positivo reportado |
| `eventos_auditoria` | Traza de cambios de estado (RNF-08) | día lógico, tipo, entidad, id, estado previo/nuevo, motivo, payload |
| `resumen_jornada` | Snapshot de cierre del día lógico (no es fuente de verdad en vivo) | día lógico, perfil, check-in a tiempo, rutina ok, tareas verificadas/totales, minutos de foco, strikes, modo estricto, manipulaciones |

`contexto_actual` no es tabla: es el último evento `CONTEXTO` en `eventos_auditoria`, cacheado en memoria por `ContextTracker`.

## 3. Estados

### 3.1 Tarea (`tareas_diarias.estado`)
`PENDIENTE`, `EN_PROGRESO`, `VERIFICADA`, `PENDIENTE_VALIDACION_TECNICA`, `POSPUESTA`, `VENCIDA`. Diagrama en `flujo_estado/focus-timer.md`.

### 3.2 Sesión de foco (`sesiones_foco.estado`)
`ACTIVA`, `PAUSADA_POR_APP`, `LISTA_PARA_CIERRE`, `COMPLETADA`, `CANCELADA`, `ABANDONADA`.

### 3.3 Paso de rutina (`registro_rutina.estado`)
`PENDIENTE`, `COMPLETADO`, `PENDIENTE_VALIDACION_TECNICA`.

### 3.4 Fase del día — derivada, no persistida
`CHECKIN_PENDIENTE_ESTRICTO`, `RUTINA_PENDIENTE`, `PRODUCTIVA`, `OCIO_DISPONIBLE`. Ver ADR-007.

## 4. Relaciones
```
perfiles_horarios 1─* pasos_rutina 1─* registro_rutina
perfiles_horarios 1─* override_perfil
zonas_contexto    1─* zonas_wifi
zonas_contexto    1─* tareas_diarias (zona_requerida_id, opcional)
tareas_diarias    1─* sesiones_foco 1─* intervalos_foco
tareas_diarias    1─* recordatorios_obligacion
retos_ingles      1─* intentos_reto 0..1─1 concesiones_ocio
```
No hay dependencias circulares: las tablas de hechos apuntan a catálogos/plantillas, nunca al revés. `eventos_auditoria` referencia entidades por (`entidad`, `entidad_id`) sin clave foránea, para no acoplar.

## 5. Sincronización
- Se sincronizan todas las tablas excepto `zonas_contexto`/`zonas_wifi` (privacidad de ubicación) y las cachés derivables.
- Postgres replica el esquema con `user_id` + RLS (ADR-004).
