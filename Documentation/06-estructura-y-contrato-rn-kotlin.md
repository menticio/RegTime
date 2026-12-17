# Estructura del Proyecto y Contrato React Native ↔ Kotlin

## 1. Estructura de carpetas
```
RegTime/
├── src/                                   # React Native (TypeScript, New Architecture)
│   ├── native/
│   │   ├── NativeGuardModule.ts           # Spec Codegen = contrato tipado
│   │   ├── types.ts                       # EstadoDia, Tarea, Perfil, ReasonCode, Permisos…
│   │   ├── guardEvents.ts                 # Suscripción a eventos nativos
│   │   └── useEstadoDia.ts                # Pull al montar/AppState + eventos como invalidación
│   ├── screens/
│   │   ├── OnboardingPermisosScreen.tsx
│   │   ├── ClasificarAppsScreen.tsx
│   │   ├── PerfilScreen.tsx
│   │   ├── PerfilesZonasScreen.tsx
│   │   ├── CheckInNocturnoScreen.tsx
│   │   ├── RutinaMatutinaScreen.tsx
│   │   ├── HomeEstadoScreen.tsx
│   │   ├── FocusTimerScreen.tsx
│   │   ├── RetoInglesScreen.tsx
│   │   └── DashboardImpactoScreen.tsx
│   └── navigation/linking.ts              # Deep links desde BlockActivity (regtime://…)
├── android/app/src/main/java/com/regtime/
│   ├── core/time/
│   │   ├── Clock.kt                       # Interfaz inyectable (pared + monotónico + boot_count)
│   │   └── DayClock.kt                    # fecha_logica, franjas, perfil efectivo
│   ├── data/
│   │   ├── db/AppDatabase.kt              # Room, WAL, exportSchema
│   │   ├── db/entities/*.kt
│   │   ├── db/dao/*.kt
│   │   └── repo/DaySnapshotRepository.kt
│   ├── domain/
│   │   ├── gatekeeper/DaySnapshot.kt
│   │   ├── gatekeeper/Decision.kt         # + ReasonCode
│   │   ├── gatekeeper/GatekeeperEngine.kt # Función pura (precedencia-reglas.md)
│   │   ├── access/AccessPolicy.kt         # Ejecuta la decisión
│   │   ├── focus/FocusSessionManager.kt
│   │   ├── strikes/StrikeManager.kt
│   │   ├── challenge/ChallengeEngine.kt
│   │   └── context/ContextTracker.kt
│   ├── platform/
│   │   ├── monitor/GuardAccessibilityService.kt
│   │   ├── monitor/ForegroundAppMonitor.kt  # Único detector de app activa
│   │   ├── block/BlockActivity.kt           # Pantalla de bloqueo nativa
│   │   ├── focus/FocusForegroundService.kt  # Solo notificación del cronómetro
│   │   ├── visual/VisualGuard.kt            # takeScreenshot → LiteRT → descarte
│   │   ├── location/WifiContextSource.kt
│   │   ├── location/GeofenceSource.kt
│   │   ├── permissions/PermissionChecker.kt
│   │   └── system/{BootReceiver, HealthCheckWorker, TimeChangeReceiver}.kt
│   ├── sync/SyncWorker.kt                   # WorkManager → Supabase
│   └── bridge/{GuardModule, GuardPackage, GuardEvents}.kt
├── android/app/src/main/res/xml/accessibility_service_config.xml
├── android/app/src/test/.../{GatekeeperEngineTest, DayClockTest, FocusSessionManagerTest}.kt
└── supabase/migrations/*.sql
```

## 2. Principios del contrato
1. **TurboModule con Codegen**: `NativeGuardModule.ts` es el contrato; la interfaz Kotlin se genera a partir de él.
2. **Kotlin es la fuente de verdad.** RN nunca accede a SQLite.
3. **Los eventos son invalidaciones, no estado.** Si RN no está vivo, los eventos se pierden: RN siempre llama a `getEstadoDia()` al montarse y al volver a primer plano (`AppState`), y usa los eventos solo para refrescar.
4. **Payloads tipados**, nunca `json: string`.
5. **Errores tipados**: `Promise.reject(code, message)` con `E_VALIDACION`, `E_PERMISO`, `E_REGLA`, `E_NO_ENCONTRADO`, `E_ESTADO_INVALIDO`.
6. **Validación en Kotlin**: toda regla anti-trampa (cantidad de tareas, sellado, respuesta del reto, tiempo de foco, ubicación) se valida en la capa nativa; la UI solo presenta.
7. Nombres en español, consistentes con el modelo de datos.

## 3. Comandos (RN → Kotlin)

Fuente de verdad: `src/native/NativeGuardModule.ts`. Los enums viajan como `string` y se tipan en `src/native/types.ts`.

### Implementados (Fases 0–6)

| Comando | Descripción |
|---|---|
| `ping(): string` | Prueba del puente. |
| `getEstadoDia(): EstadoDiaNativo` | Fecha lógica, fase derivada, franja, motivos sin ocio, modo estricto, perfil, progreso de rutina y tareas, check-in de la noche, fecha objetivo del check-in, concesión vigente y enfriamiento por strikes (`enfriamientoHastaMs`). |
| `getPermisos(): Permisos` | Accesibilidad habilitada/conectada, batería, notificaciones, ubicación, estadísticas de uso, dispositivo. |
| `openAccessibilitySettings()` / `openAppDetailsSettings()` / `requestIgnoreBatteryOptimizations()` / `openUsageAccessSettings()` | Accesos directos de onboarding (CU-12). |
| `listarAppsInstaladas(): AppInstalada[]` | Apps con launcher fuera de la lista dura, con su categoría. |
| `clasificarApps(apps)` | Guarda la categoría (RF-02). |
| `marcarRiesgoVisual(packageName, label, riesgo)` | CU-09: incluye la app en el escaneo visual (sin clasificar queda `NEUTRA`). |
| `listarPerfiles()` / `guardarPerfil(perfil)` | CRUD de perfiles; valida solapes de días, 23:00, 20–40 min, un solo predeterminado. |
| `getPasosRutina()` / `guardarPasosRutina(pasos)` | Plantilla de rutina del perfil efectivo con el estado de hoy. |
| `iniciarPasoRutina(pasoId)` / `completarPasoRutina(pasoId, alternativaTecnica)` | Temporizador medido en Kotlin; alternativa técnica (RN-06). En un paso `FOTO` la alternativa solo se acepta tras una foto con poca luz. |
| `validarPasoConFoto(pasoId)` | RF-07 / CU-03: Kotlin abre la cámara (CameraX), mide la luminancia y decide. Devuelve `COMPLETADO` o `BAJA_LUZ` (fallo técnico registrado); rechaza con `E_CANCELADO` si se cierra la cámara y `E_PERMISO` sin permiso de cámara. |
| `forzarPerfilHoy(perfilId, motivo)` / `getPerfilForzadoHoy()` | Override del perfil para el día lógico actual (RF-01); `perfilId = ''` lo quita. |
| `registrarCheckin(tareas): fechaObjetivo` | Valida min/max, requerida para ocio, sellado RN-08. Métodos disponibles: `CONFIRMACION`, `FOCUS_TIMER` (1–480 min, lista blanca opcional), `UBICACION` (zona existente) y `FOTO`; una tarea crítica exige hora límite. |
| `getTareasHoy()` / `confirmarTarea(tareaId, nota)` | Tareas del día lógico (persiste `VENCIDA` al leer); confirmación de `CONFIRMACION` (marca tardía si pasó la hora límite). |
| `agregarTareaAdHoc(tarea)` / `posponerTarea(tareaId, motivo)` | CU-11 (nunca se eliminan tareas); RN-08: 1 posposición por día, nunca de una tarea requerida para ocio. |
| `responderRecordatorio(tareaId, respuesta)` | CU-06: `SI` (solo confirma `CONFIRMACION`), `AUN_NO`, `POSPONER`. |
| `completarTareaUbicacion(tareaId, alternativaTecnica)` | CU-05 / RF-09: Wi-Fi de la zona o GPS dentro del radio; *mock* rechazado y auditado como `MANIPULACION`. Devuelve `VERIFICADA`, `SIN_SENAL` (fallo técnico registrado) o `PENDIENTE_VALIDACION_TECNICA` (alternativa, solo tras un fallo). |
| `completarTareaFoto(tareaId, alternativaTecnica)` | RF-07: como `validarPasoConFoto` para tareas `FOTO`. Devuelve `VERIFICADA`, `BAJA_LUZ` o `PENDIENTE_VALIDACION_TECNICA` (alternativa, solo tras una foto con poca luz). |
| `listarZonas()` / `guardarZona(zona)` / `eliminarZona(zonaId)` | RF-03: zonas `CASA`/`EMPRESA` con redes Wi-Fi y/o geocerca (radio 100–5000 m). Guardar o eliminar re-registra las geocercas. |
| `getContexto()` / `getLecturaActual()` | Contexto vigente y su fuente (`WIFI`, `GEOCERCA`, `NINGUNA`); SSID y ubicación actuales para configurar zonas. |
| `getFocus()` / `iniciarFocus(tareaId)` / `pausarFocus()` / `reanudarFocus()` / `cancelarFocus()` / `cerrarFocus(nota)` | CU-04. `getFocus` devuelve `sesionId = ''` si no hay sesión viva. Cerrar exige el tiempo mínimo y una nota. |
| `solicitarReto(packageName, modalidad)` | CU-08: Kotlin elige el término (Leitner) y devuelve el reto sin la respuesta. `packageName = ''` es práctica; `modalidad = ''` usa la preferida del término. Cambiar solo la modalidad conserva el término y el intento (FA-01). |
| `responderReto(retoId, respuesta, modalidad)` | Kotlin evalúa y, si la app pedía reto en ese momento (regla 12), crea la concesión `RETO` (RN-10). Primer fallo → pista; segundo → respuesta correcta y reto nuevo en `SELECCION` (FA-02). En `VOZ` la respuesta son las alternativas de la transcripción separadas por `\n`. |
| `getProgresoRetos()` / `getVozDisponible()` / `escucharIngles()` | Términos por caja y aciertos de hoy; reconocimiento de voz en inglés sin conexión (la modalidad `VOZ` se oculta si no existe). |
| `abrirApp(packageName)` | Abre la app recién desbloqueada. |
| `getMetricas(dias)` | CU-10: agregados de los últimos `dias` (1–366) días lógicos **cerrados**, leídos de Room; cierra antes los días pendientes. `minutosEntretenimiento = -1` sin estadísticas de uso. |
| `getEstadoSync()` / `forzarSync()` | Proyecto configurado, cuenta, filas pendientes, último respaldo y último error; `forzarSync` sube ahora (rechaza con `E_SYNC`). |
| `iniciarSesionNube(email, password)` / `cerrarSesionNube()` | Supabase Auth del único usuario. La contraseña no se guarda; solo los tokens. |
| `getProteccionVisual()` / `setUmbralVisual(umbral)` | CU-09: modelo instalado, captura disponible, apps de riesgo, umbral (0,5–0,99), contadores de captura/inferencia/ahorro y strikes de hoy. |
| `reportarFalsoPositivo(strikeId)` | FA-02: marca el strike para ajustar el umbral; no lo revierte. |
| `getSpikeLog(limit)` / `clearSpikeLog()` | Diagnóstico de la Fase 0 (latencia y ciclo de vida del servicio). |

### Planificados

Ninguno: el contrato de las Fases 0–6 está completo. Los eventos de la §4 siguen pendientes.

## 4. Eventos (Kotlin → RN)

Aún no implementados: hasta la Fase 2 la UI consulta el estado al montar y al volver a primer plano (principio 3); la pantalla de Focus consulta `getFocus()` como máximo una vez por segundo mientras está montada. Los recordatorios de CU-06 llegan como notificación con respuestas rápidas.

| Evento | Payload | Nota |
|---|---|---|
| `onEstadoDiaCambiado` | `{ fase, motivos: ReasonCode[] }` | Invalidación del estado del día. |
| `onTareaCambiada` | `{ tareaId, estado }` | |
| `onFocusActualizado` | `{ sesionId, estado, segundosValidos }` | Máx. 1/s y solo mientras la pantalla de Focus esté montada. |
| `onContextoCambiado` | `{ contexto, fuente: 'WIFI' \| 'GEOCERCA' }` | |
| `onRecordatorioObligacion` | `{ tareaId }` | |
| `onStrike` | `{ numero, ciclo, packageName, bloqueadoHasta? }` | |
| `onPermisosCambiados` | `{ faltantes: TipoPermiso[] }` | Protección degradada (CU-12). |
| `onCambioDiaLogico` | `{ fechaLogica }` | |

## 5. Plan de construcción por fases

### Fase 0 — Spikes de riesgo en dispositivo físico (3–5 días)
- Proyecto RN (New Architecture) + TurboModule `ping()`.
- `AccessibilityService` mínimo + `BlockActivity`: medir latencia (< 500 ms), funcionamiento con la app RN cerrada, supervivencia de una noche, "ajustes restringidos" del sideload.
- (Opcional) `takeScreenshot()` + modelo LiteRT: ms/frame y temperatura.
- Salida: números reales anotados en ADR-003/ADR-006; `minSdk 30` confirmado.

### Fase 1 — Núcleo: día lógico, perfiles, check-in, rutina y Gatekeeper (2–3 semanas)
- Kotlin: `Clock`, `DayClock`, Room v1 (perfiles, override, apps, pasos/registro de rutina, check-ins, tareas, concesiones, auditoría), `DaySnapshotRepository`, `GatekeeperEngine` (filas 0, 3, 4, 5, 7, 9, 10, 11, 13), `AccessPolicy`, `GuardAccessibilityService`, `ForegroundAppMonitor`, `BlockActivity`, `PermissionChecker`, `BootReceiver`, `HealthCheckWorker`, bridge.
- RN: `NativeGuardModule.ts`, `types.ts`, `useEstadoDia.ts`, Onboarding, Clasificar apps, Perfil, Check-in, Rutina (confirmación + temporizador), Home.
- Tests: `GatekeeperEngineTest` (tabla de casos por regla), `DayClockTest` (23:59, 00:30, 03:59, 04:00, cambio L-V → sábado).
- Criterio de salida: una semana de uso real sin muerte del servicio ni bloqueos falsos.

### Fase 2 — Focus Timer y obligaciones laborales (2 semanas)
`FocusSessionManager` + `intervalos_foco`, `FocusForegroundService`, regla 2, rigor `PAUSAR`/`REINICIAR`, tareas `CONFIRMACION`, CU-11, `VENCIDA` (regla 6), recordatorios con anti-fatiga, modo estricto completo. Test: muerte del proceso a mitad de sesión.

### Fase 3 — Contexto Wi-Fi → Geocercas (1–2 semanas)
`WifiContextSource`, luego `GeofenceSource`; `ContextTracker`, regla 8, tareas `UBICACION` con detección de mock.

### Fase 4 — Retos de inglés (1–2 semanas)
Banco semilla en assets, Leitner, modalidades `SELECCION` → `ESCRITURA` → `VOZ` (solo si hay reconocimiento offline), concesiones (reglas 11–12). Foto de rutina con CameraX + luminancia.

**Notas de implementación (Fase 4):**
- **Banco semilla:** `assets/retos/semilla.json` (960 términos con significado en español y un ejemplo: 369 B1 de trabajo y tecnología y 591 B2 de trabajo y tecnología, petróleo y perforación, phrasal verbs e idioms, y vida diaria). El campo opcional `n` guarda el nivel MCER (sin él, B1) en `retos_ingles.nivel`. Se fusiona por término al arrancar la app: una actualización agrega términos sin tocar el progreso. El nivel del usuario aún no filtra la selección.
- **Reto:** se muestra el significado en español y el ejemplo con el término oculto (`____`); se responde con el término en inglés. El reto en curso vive en memoria: si el proceso muere se pide otro.
- **Evaluación (Kotlin):** minúsculas, sin tildes ni apóstrofos, guiones como espacio. `ESCRITURA` admite Levenshtein ≤ 1 solo en términos de 4 letras o más (con 1 error, `bug` aceptaría `bag`). `SELECCION` exige la opción exacta. `VOZ` acepta cualquier alternativa de la transcripción que coincida o que contenga el término como palabras completas.
- **Leitner (5 cajas):** intervalos de 10 min, 1, 3, 7 y 14 días. Acierto al primer intento → sube de caja; acierto tras la pista → se queda; primer fallo → queda vencido para repasar pronto; segundo fallo → caja 1. Orden de selección: vencidos (caja más baja y más atrasados), nuevos al azar, luego el más próximo; nunca repite el término recién mostrado.
- **Concesión (RN-10):** solo si, al acertar, el Gatekeeper pediría reto para esa app (regla 12). Cubre toda la categoría de ocio (`package_name` NULL) durante `duracion_concesion_min`. No se recorta al fin de la ventana: la fila 7 bloquea al salir de ella y revoca la concesión. Si no se crea, la respuesta dice por qué (`sinConcesion`).
- **Flujo:** `BlockActivity` con solo `RETO_REQUERIDO` muestra «Resolver reto», que abre `regtime://reto?app=<package>` en la pestaña Inglés; al acertar se ofrece abrir la app. La pestaña Inglés sin enlace es práctica (no crea concesión). El reto se activa por perfil («Pedir reto»); los perfiles existentes siguen con «Abrir directo» hasta que se cambie.
- **Voz:** `SpeechRecognizer` en el dispositivo con `EXTRA_PREFER_OFFLINE`. Android 13+: solo si el paquete de inglés está instalado. Android 12: si hay reconocedor local (si falta el idioma, falla y se sugiere otra modalidad). Android 11: `VOZ` oculta. El audio no se guarda.
- **Foto (RF-07):** `FotoActivity` (CameraX: vista previa + análisis). Al pulsar «Tomar foto» se promedia la luma (plano Y) de 5 fotogramas; umbral 50/255. Solo la medición sale de la actividad: la imagen no se escribe a disco ni pasa por JS (RNF-03). La evidencia guarda la luminancia, nunca la imagen. Con poca luz se registra el fallo técnico, que habilita la alternativa (RN-06); un paso o tarea en validación técnica se completa después con una foto válida. La hora de reintento configurable de CU-03 FA-01 (ej. 06:30) no se implementó: se puede reintentar en cualquier momento.

### Fase 5 — Sync y Dashboard (1–2 semanas)
`SyncWorker`, Supabase Auth + RLS, `supabase/migrations/`, cierre de `resumen_jornada`, `DashboardImpactoScreen` desde Room.

**Notas de implementación (Fase 5):**
- **Cierre del día (`resumen_jornada`, Room v5):** cada día lógico terminado y con actividad se resume una sola vez (al abrir Métricas, en el health-check de 15 min y antes de cada sync). Rutina cumplida = todos los pasos completados o en validación técnica. Minutos de foco = sesiones `COMPLETADA`. Retos = intentos aprobados entre los despertares de ese día y el siguiente. Strikes = 0 hasta la Fase 6. Minutos de ocio = estadísticas de uso del SO (permiso especial opcional; `NULL` sin él o si el día tiene más de 6 días, porque el SO ya no conserva los eventos).
- **Métricas (CU-10):** solo días cerrados (hoy no cuenta). Día limpio = sin strikes ni manipulaciones. Rangos de 7, 30 y 90 días.
- **Sync (§4.3, RNF-10):** `SyncService` lee cada tabla con SQL genérico (`version > synced_version`, lotes de 500), sube por PostgREST con `on_conflict=user_id,<clave>` y `resolution=merge-duplicates`, y marca `synced_version = v ... AND version = v`. No viaja `synced_version`. Token renovado 1 min antes de vencer y una vez tras un 401; si la renovación falla, la sesión se cierra.
- **`SyncWorker`:** cada 12 h con red y backoff exponencial (10 min) solo ante errores de red o 5xx/408/429. Sin proyecto configurado o sin sesión no hace nada.
- **Configuración:** `supabase.url` y `supabase.anonKey` en `android/local.properties` (o variables de entorno) → `BuildConfig`. Sin ellas la app compila con el respaldo desactivado. Pasos en `supabase/README.md`.
- **Esquema remoto:** `supabase/migrations/` espeja Room (tipos SQLite, fechas lógicas como `date`, booleanos 0/1) con `user_id` y RLS; sin claves foráneas ni CHECKs. `SupabaseMigracionTest` exige que coincida con el esquema exportado de Room.
- **HTTP sin SDK:** `HttpURLConnection` contra GoTrue y PostgREST (sin dependencias nuevas). Los tokens viven en preferencias privadas (`allowBackup=false`).

### Fase 6 — Escáner visual y strikes (2–3 semanas)
`VisualGuard`, `StrikeManager`, regla 1, revocación de concesiones, reporte de falso positivo, presupuesto térmico.

**Notas de implementación (Fase 6):**
- **Strikes (`eventos_strike`, Room v6):** `StrikeService` aplica RN-04 con `ReglasStrike` (puro). Ciclo 1: strikes 1 y 2 = advertencia, 3 = enfriamiento de `enfriamiento_min_strike3`. Vencido el enfriamiento empieza el ciclo 2: la primera detección bloquea hasta el despertar siguiente (fin del día lógico). Una detección con un bloqueo vigente (en otra app de riesgo que no es de ocio) también pasa a bloqueo del día. Todo se reinicia con el día lógico.
- **Fila 1:** el snapshot toma el bloqueo vigente de los strikes del día (pared **y** monotónico: cambiar la hora no lo acorta; tras reiniciar cuenta solo la pared). Al registrar un enfriamiento o bloqueo se revocan las concesiones vigentes. `resumen_jornada.strikes` ya cuenta los strikes reales.
- **Escaneo (`VisualGuard`):** solo en apps marcadas «Riesgo visual» (pestaña Apps), cuando el Gatekeeper las permite y con la pantalla encendida. `takeScreenshot()` cada 1,5 s (3 s con estado térmico ≥ moderado o batería < 15 %), dHash 9×8 para saltar capturas sin cambio, inferencia con LiteRT (CPU, 2 hilos). Captura fallida (`FLAG_SECURE`, límite de frecuencia) = sin strike, se cuenta. Al detectar: HOME primero, luego strike y `BlockActivity` («Strike n/3», enfriamiento o bloqueo del día, con «Reportar falso positivo»). La copia del bitmap vive solo en la iteración y se recicla en `finally`; las métricas son contadores, nunca capturas ni puntuaciones por frame.
- **Modelo:** no viene en el repositorio (licencia y precisión por validar, ADR-003). Se instala como `android/app/src/main/assets/modelos/explicito.tflite` (≤ 10 MB) con `explicito.json`: `{"entrada": "FLOAT_0_1" | "FLOAT_MENOS1_1", "clasesPositivas": [índices]}` (los modelos `uint8` se detectan solos). La puntuación es la suma de las clases positivas; con una sola salida, esa salida. Sin modelo, la protección visual no escanea y Permisos lo indica. Umbral por defecto 0,8, configurable en Permisos (0,6–0,9).
- **Pendiente:** delegado GPU/NNAPI (hoy solo CPU) y validar en el teléfono el tiempo por inferencia y la temperatura (Permisos muestra los ms promedio).
