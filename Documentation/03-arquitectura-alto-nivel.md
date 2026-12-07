# Arquitectura de Alto Nivel — Sistema de Gestión Consciente del Tiempo y Bienestar Digital

## 1. Estilo y Enfoque Arquitectónico
El sistema adopta una arquitectura **Local-First (Offline-First)** orientada a eventos, con sincronización asíncrona unidireccional hacia la nube.

- **Ejecución crítica local:** reglas de bloqueo, temporizadores de foco, contexto, retos de inglés y detección visual operan en el dispositivo sin internet, con intercepción < 1 s.
- **Estado derivado, no persistido:** la base local guarda *hechos* (tareas, pasos completados, intervalos de foco, strikes, concesiones, contexto). La "fase del día" y la decisión de acceso se **calculan** a partir de esos hechos mediante una función pura (ADR-007). Así no hay transiciones perdidas tras la muerte del proceso.
- **Analítica y respaldo en la nube:** los registros se copian por lotes hacia PostgreSQL (Supabase) cuando hay conectividad. La nube nunca es fuente de verdad (ADR-002, ADR-004).

## 2. Contexto y Fronteras del Sistema

### 2.1 Actores y Sistemas Externos
- **Usuario:** configura perfiles, registra prioridades, ejecuta su rutina, completa validaciones, resuelve retos y consulta métricas.
- **Sistema Operativo Android (API 30+):**
  - `AccessibilityService`: detección de la app en primer plano, acción de salida (HOME) y capturas de pantalla (`takeScreenshot`) — ADR-006.
  - `ConnectivityManager` (Wi-Fi/SSID) y Geofencing de Google Play Services.
  - `UsageStatsManager`: solo métricas de uso (CU-10), no intercepción.
  - CameraX (foto en vivo), `SpeechRecognizer` (voz offline si disponible), `WorkManager`, `AlarmManager`.
- **Supabase (PostgreSQL + Auth + RLS):** recibe el historial sincronizado.

### 2.2 Frontera Interna
- **Capa de Presentación (React Native / TypeScript):** pantallas de configuración, check-in, rutina, Focus Timer, retos, métricas y onboarding.
- **Capa de Dominio, Vigilancia y Persistencia (Kotlin + Room/SQLite):** motor de reglas, servicios, adaptadores del SO, sincronización y la pantalla de bloqueo nativa.

## 3. Vista de Contenedores y Capas

| Capa / Contenedor | Tecnología | Responsabilidad principal |
|---|---|---|
| 1. Presentación (UI) | React Native (TypeScript, New Architecture) | Interfaces de usuario. Nunca accede a SQLite directamente; todo pasa por el módulo nativo. |
| 2. Puente nativo | TurboModule con Codegen | Contrato tipado: comandos RN → Kotlin y eventos Kotlin → RN (`06-estructura-y-contrato-rn-kotlin.md`). Los eventos son invalidaciones; RN siempre consulta el estado al montarse o volver a primer plano. |
| 3. Dominio y motor de reglas | Kotlin puro (sin dependencias Android) | `GatekeeperEngine` (función pura sobre `DaySnapshot`), `DayClock`, `StrikeManager`, `FocusSessionManager`, `ChallengeEngine`, `ContextTracker`. |
| 4. Servicios de plataforma | `AccessibilityService`, FGS de Focus, WorkManager, receptores | Detección de app activa (un único monitor), bloqueo, captura visual, notificación del Focus Timer, health-check, re-registro tras arranque, sincronización. |
| 5. Pantalla de bloqueo | Activity nativa Kotlin | Muestra motivos de bloqueo en < 1 s sin cargar el bundle JS; enlaza a la app RN mediante deep link. |
| 6. Adaptadores del SO e IA local | Android SDK + LiteRT (TFLite) | Permisos, Wi-Fi/ubicación, cámara/luminancia, modelo de desnudez on-device. |
| 7. Persistencia local | Room (SQLite, WAL, claves foráneas activas) | Fuente de verdad. Kotlin es su único escritor. Cada tabla sincronizable lleva `version`, `synced_version`, `deleted_at`. |
| 8. Analítica y respaldo remoto | Supabase (PostgreSQL) | Recepción idempotente por lotes; Auth de un solo usuario + RLS. |

### 3.1 Grafo de dependencias (sin ciclos)
```
GuardAccessibilityService ──► ForegroundAppMonitor ──► AccessPolicy
                                                         │ construye
                                                         ▼
                                                DaySnapshotRepository ──► Room DAOs ◄── escriben ── StrikeManager,
                                                         │                                         FocusSessionManager,
                                                         ▼                                         ChallengeEngine,
                                                GatekeeperEngine (puro)                            ContextTracker, DayClock
                                                         │
                                                         ▼
                                   Decision(PERMITIR | BLOQUEAR(motivos) | PEDIR_RETO | PAUSAR_FOCUS)
                                                         │
                                                         ▼
                                        BlockActivity / FocusSessionManager.pausar()
```
Reglas: los *managers* escriben hechos y nunca llaman al Gatekeeper; el Gatekeeper solo lee un snapshot inmutable; un único `AccessPolicy` ejecuta la decisión. Hay **un solo** detector de app en primer plano.

## 4. Flujos Críticos de Interacción

### 4.1 Control de Acceso (Gatekeeper + Reto de Inglés)
1. El usuario abre una app.
2. `GuardAccessibilityService` recibe `TYPE_WINDOW_STATE_CHANGED` e informa al `ForegroundAppMonitor` (con debounce e ignorando la lista dura y el propio paquete).
3. `AccessPolicy` obtiene el `DaySnapshot` y llama a `GatekeeperEngine.evaluar()`.
4. La evaluación sigue **exclusivamente** la tabla de `flujo_estado/precedencia-reglas.md` y devuelve la decisión con todos los motivos incumplidos.
5. `BLOQUEAR` → acción HOME + `BlockActivity`. `PEDIR_RETO` → `BlockActivity` abre la pantalla de reto en RN; al acertar, Kotlin crea la concesión. `PAUSAR_FOCUS` → pausa la sesión y bloquea.

### 4.2 Protección Visual y Sistema de 3 Strikes
1. Con pantalla encendida y una app de riesgo visual en primer plano, el servicio llama a `takeScreenshot()` cada ≤ 1,5 s.
2. Reduce a miniatura, compara su hash con el anterior y descarta frames sin cambios.
3. Ejecuta el modelo local; el bitmap se libera en un bloque `finally` y nunca se escribe a disco.
4. Si supera el umbral: HOME, `StrikeManager` registra el strike en su ciclo y, al tercero, fija `bloqueado_hasta` (monotónico + pared). Ver `flujo_estado/proteccion-visual.md`.
5. Se reduce la frecuencia de escaneo si el estado térmico es ≥ moderado o la batería < 15 %.

### 4.3 Sincronización Local → Nube
1. Toda escritura local incrementa `version` de la fila.
2. `SyncWorker` (WorkManager, restricción de red, backoff exponencial) selecciona filas con `version > synced_version` en lotes de ≤ 500.
3. Envía `upsert` (ON CONFLICT por UUID) a Supabase autenticado como el usuario.
4. Al confirmar, ejecuta `UPDATE … SET synced_version = :v WHERE id = :id AND version = :v`; si la fila cambió durante el envío, queda pendiente para el siguiente lote.
5. Los borrados son lógicos (`deleted_at`). No hay descarga desde la nube en el MVP.

### 4.4 Supervivencia y Recuperación
- `BootReceiver`: re-registra geocercas y alarmas tras reinicio o cambio de proveedores de ubicación.
- `HealthCheckWorker` (cada 15 min): verifica que el servicio de accesibilidad esté habilitado; si no, notifica y registra `MANIPULACION`.
- Al iniciar el proceso, `FocusSessionManager` y `StrikeManager` reconstruyen su estado desde Room.
- Cambios de hora del sistema (`ACTION_TIME_CHANGED`) se auditan; las duraciones usan reloj monotónico.

## 5. Decisiones Arquitectónicas Clave (resumen)
- **ADR-001 — Híbrido React Native + Kotlin Nativo.**
- **ADR-002 — SQLite (Room) como fuente de verdad, sincronización solo de subida.**
- **ADR-003 — Inferencia visual 100 % on-device con descarte inmediato.**
- **ADR-004 — Supabase (PostgreSQL) para analítica y respaldo.**
- **ADR-005 — Motor de reglas centralizado con precedencia y tolerancia a fallos técnicos.**
- **ADR-006 — `AccessibilityService` como mecanismo único de detección, bloqueo y captura; distribución por sideload.**
- **ADR-007 — Gatekeeper como función pura sobre un snapshot; estados derivados.**
