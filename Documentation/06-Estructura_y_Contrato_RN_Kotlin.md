proyecto-conciencia-tiempo/
├── src/                          # Capa React Native (TypeScript)
│   ├── screens/
│   │   ├── CheckInNocturnoScreen.tsx
│   │   ├── RutinaMatutinaScreen.tsx
│   │   ├── FocusTimerScreen.tsx
│   │   ├── RetoInglesModal.tsx
│   │   ├── BloqueoStrikeScreen.tsx
│   │   ├── PerfilesZonasScreen.tsx
│   │   └── DashboardImpactoScreen.tsx
│   ├── bridge/
│   │   ├── nativeGuardBridge.ts  # Llamadas a módulos nativos en Kotlin
│   │   └── nativeEvents.ts       # Suscripción a eventos emitidos por Kotlin
│   ├── store/
│   │   └── estadoDiaStore.ts     # Estado de UI sincronizado con eventos nativos
│   └── sync/
│       └── cloudSyncService.ts   # Envío por lotes a Supabase / Neon (PostgreSQL)
└── android/app/src/main/java/... # Capa Nativa (Kotlin)
    ├── domain/
    │   ├── GatekeeperEngine.kt   # Precedencia de reglas y decisión de acceso
    │   ├── StrikeManager.kt      # Conteo 1..3 y enfriamiento de 20-40 min
    │   └── EnglishChallengeEngine.kt
    ├── background/
    │   ├── FocusTimerService.kt  # ForegroundService con control de app activa
    │   ├── AppUsageWatcher.kt    # Detección de app en primer plano y bloqueos
    │   ├── ContextLocationReceiver.kt # Geofencing + Wi-Fi (Casa / Empresa / Tránsito)
    │   └── VisualGuardPipeline.kt # Escaneo local y descarte inmediato de imagen
    ├── data/
    │   ├── AppDatabase.kt        # SQLite local (fuente de verdad)
    │   └── SyncQueueDao.kt       # Registros pendientes (synced = 0)
    └── bridge/
        ├── GuardModule.kt        # Métodos expuestos a React Native
        └── GuardEventEmitter.kt  # Emisión de eventos hacia JS/TS
2. Contrato de Comunicación: React Native ↔ Kotlin
Para mantener el contrato limpio y predecible, divídelo en Comandos (RN → Kotlin) y Eventos (Kotlin → RN).

A. Comandos que React Native invoca en Kotlin (GuardModule)
getEstadoDiaActual() → Devuelve el estado consolidado (gatekeeperState, contextoActual, strikesHoy, enfriamientoHasta, tareasPendientesCount).

guardarPerfilHorario(perfilJson) → Actualiza horarios híbridos (despertar, límite 11:00 p. m., ventanas, enfriamiento de 20–40 min).

guardarZonasContexto(zonasJson) → Registra geocercas (Casa, Empresa) y redes Wi-Fi.

registrarTareasNocturnas(tareasJson) → Guarda prioridades del día siguiente y su método de verificación.

iniciarFocusTimer(tareaId, minutosRequeridos, appsPermitidas) → Arranca el temporizador vigilado por el servicio nativo.

validarPasoRutina(pasoId, evidenciaMeta) → Registra hábito matutino (incluyendo resultado de luz/foto o alternativa técnica).

notificarResultadoRetoIngles(retoId, aprobado) → Informa a Kotlin si el reto de voz/escritura/contexto fue superado para liberar el acceso.

obtenerLoteSinSincronizar(limite) → Entrega filas con synced = 0 para que el sincronizador las suba a PostgreSQL (Supabase/Neon).

B. Eventos que Kotlin emite hacia React Native (GuardEventEmitter)
ON_GATEKEEPER_STATE_CHANGED → Cambió el estado del día (ej. RUTINA_MATUTINA_PENDIENTE → FASE_PRODUCTIVA_ACTIVA → OCIO_HABILITADO).

ON_CONTEXT_CHANGED → Entró o salió de geocerca o cambió red Wi-Fi (CASA, TRANSITO, EMPRESA).

ON_FOCUS_TICK_OR_PAUSED → Actualiza segundos válidos o avisa que se pausó por abrir una app fuera de la lista blanca.

ON_OBLIGATION_REMINDER → Dispara recordatorio de tarea pendiente de Empresa / Prácticas durante uso neutro.

ON_STRIKE_TRIGGERED → Informa strikeCount (1, 2, 3), app detectada y enfriamientoHasta (cuando llega a 3).

3. Plan de Construcción por Fases (MVP sin Abordarlo Todo de Golpe)
Con una rutina de prácticas, transporte y proyectos personales, construir todo en una sola tanda es el mayor riesgo de estancarse. Este orden por fases te da valor desde la primera semana:

Fase 1 — Núcleo de Horario, Rutina y Focus Timer: Perfiles híbridos, check-in nocturno (límite 11:00 p. m.), rutina matutina, Focus Timer ligado a apps permitidas y SQLite local.

Fase 2 — Contexto GPS/Wi-Fi y Guardián de Empresa: Geocercas (Casa / Empresa), modo tránsito y recordatorios de obligaciones laborales en uso neutro.

Fase 3 — Retos de Inglés en Desbloqueo: Retos de voz, escritura o contexto conectados al Gatekeeper y banco de vocabulario.

Fase 4 — Escáner Visual Local (3 Strikes) y Sync Nube: Detección on-device con descarte inmediato de imagen, bloqueo de 20–40 min al tercer strike y sincronización por lotes hacia Supabase / Neon (PostgreSQL).