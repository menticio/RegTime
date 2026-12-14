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

### Implementados (Fases 0–3)

| Comando | Descripción |
|---|---|
| `ping(): string` | Prueba del puente. |
| `getEstadoDia(): EstadoDiaNativo` | Fecha lógica, fase derivada, franja, motivos sin ocio, modo estricto, perfil, progreso de rutina y tareas, check-in de la noche, fecha objetivo del check-in, concesión vigente. |
| `getPermisos(): Permisos` | Accesibilidad habilitada/conectada, batería, notificaciones, dispositivo. |
| `openAccessibilitySettings()` / `openAppDetailsSettings()` / `requestIgnoreBatteryOptimizations()` | Accesos directos de onboarding (CU-12). |
| `listarAppsInstaladas(): AppInstalada[]` | Apps con launcher fuera de la lista dura, con su categoría. |
| `clasificarApps(apps)` | Guarda la categoría (RF-02). |
| `listarPerfiles()` / `guardarPerfil(perfil)` | CRUD de perfiles; valida solapes de días, 23:00, 20–40 min, un solo predeterminado. |
| `getPasosRutina()` / `guardarPasosRutina(pasos)` | Plantilla de rutina del perfil efectivo con el estado de hoy. |
| `iniciarPasoRutina(pasoId)` / `completarPasoRutina(pasoId, alternativaTecnica)` | Temporizador medido en Kotlin; alternativa técnica (RN-06). |
| `forzarPerfilHoy(perfilId, motivo)` / `getPerfilForzadoHoy()` | Override del perfil para el día lógico actual (RF-01); `perfilId = ''` lo quita. |
| `registrarCheckin(tareas): fechaObjetivo` | Valida min/max, requerida para ocio, sellado RN-08. Métodos disponibles: `CONFIRMACION`, `FOCUS_TIMER` (1–480 min, lista blanca opcional) y `UBICACION` (zona existente); una tarea crítica exige hora límite. |
| `getTareasHoy()` / `confirmarTarea(tareaId, nota)` | Tareas del día lógico (persiste `VENCIDA` al leer); confirmación de `CONFIRMACION` (marca tardía si pasó la hora límite). |
| `agregarTareaAdHoc(tarea)` / `posponerTarea(tareaId, motivo)` | CU-11 (nunca se eliminan tareas); RN-08: 1 posposición por día, nunca de una tarea requerida para ocio. |
| `responderRecordatorio(tareaId, respuesta)` | CU-06: `SI` (solo confirma `CONFIRMACION`), `AUN_NO`, `POSPONER`. |
| `completarTareaUbicacion(tareaId, alternativaTecnica)` | CU-05 / RF-09: Wi-Fi de la zona o GPS dentro del radio; *mock* rechazado y auditado como `MANIPULACION`. Devuelve `VERIFICADA`, `SIN_SENAL` (fallo técnico registrado) o `PENDIENTE_VALIDACION_TECNICA` (alternativa, solo tras un fallo). |
| `listarZonas()` / `guardarZona(zona)` / `eliminarZona(zonaId)` | RF-03: zonas `CASA`/`EMPRESA` con redes Wi-Fi y/o geocerca (radio 100–5000 m). Guardar o eliminar re-registra las geocercas. |
| `getContexto()` / `getLecturaActual()` | Contexto vigente y su fuente (`WIFI`, `GEOCERCA`, `NINGUNA`); SSID y ubicación actuales para configurar zonas. |
| `getFocus()` / `iniciarFocus(tareaId)` / `pausarFocus()` / `reanudarFocus()` / `cancelarFocus()` / `cerrarFocus(nota)` | CU-04. `getFocus` devuelve `sesionId = ''` si no hay sesión viva. Cerrar exige el tiempo mínimo y una nota. |
| `getSpikeLog(limit)` / `clearSpikeLog()` | Diagnóstico de la Fase 0 (latencia y ciclo de vida del servicio). |

### Planificados

| Comando | Fase |
|---|---|
| `completarTarea(tareaId, evidencia)` (FOTO) | 4 |
| `solicitarReto(packageName \| null)` / `responderReto(retoId, respuesta, modalidad)` | 4 |
| `getMetricas(rango)` / `getEstadoSync()` / `forzarSync()` | 5 |
| `reportarFalsoPositivo(strikeId)` | 6 |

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

### Fase 5 — Sync y Dashboard (1–2 semanas)
`SyncWorker`, Supabase Auth + RLS, `supabase/migrations/`, cierre de `resumen_jornada`, `DashboardImpactoScreen` desde Room.

### Fase 6 — Escáner visual y strikes (2–3 semanas)
`VisualGuard`, `StrikeManager`, regla 1, revocación de concesiones, reporte de falso positivo, presupuesto térmico.
