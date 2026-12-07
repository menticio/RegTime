# 07 — Auditoría Pre-Implementación (Arquitectura, Android, Datos y Plan MVP)

> Revisión de: 01-problemática, 02-casos de uso, 03-arquitectura, 05-modelo de datos, 06-estructura/contrato, DDL.sql, ADR-001..005, flujo_estado/*, SRS.
> Severidad: 🔴 bloqueante (resolver antes de codificar) · 🟠 importante (resolver antes de la fase que lo usa) · 🟡 menor.

---

## 0. Resumen ejecutivo (las 10 decisiones que más impacto tienen)

1. 🔴 **Definir "día lógico"**: hoy nadie dice cuándo empieza/termina una jornada (04:00 vs 00:00 vs 23:00). Afecta strikes diarios, check-in, tareas, resumen y sync.
2. 🔴 **El Gatekeeper no debe ser una máquina de estados persistida, sino una función pura** `evaluar(snapshot) → Decision` con códigos de motivo. Los "estados" del diagrama se derivan; no se guardan.
3. 🔴 **Un solo detector de app en primer plano: `AccessibilityService`** (no `UsageStatsManager` por polling, y no dos watchers: hoy `FocusTimerService` y `AppUsageWatcher` vigilan ambos la app activa → doble bloqueo/condiciones de carrera).
4. 🔴 **El escaneo visual no puede basarse en `MediaProjection` todo el día** (Android 14+ exige consentimiento por sesión, se pierde al morir el proceso). Usar `AccessibilityService.takeScreenshot()` (API 30+).
5. 🔴 **Kotlin es el único dueño de SQLite** (Room). RN nunca abre la BD. **La sincronización se mueve a Kotlin (WorkManager)**; `cloudSyncService.ts` solo corre con la app abierta y contradice el "trabajador en segundo plano".
6. 🔴 **Política de desbloqueo explícita**: ¿qué tareas deben estar VERIFICADAS para ocio? ¿Todas, las "críticas", N de M? Hoy hay tres versiones distintas.
7. 🟠 **Los tiempos (Focus Timer, enfriamiento) se calculan con marcas de tiempo, no con ticks**, usando `SystemClock.elapsedRealtime()` para que cambiar la hora del sistema no sea una trampa.
8. 🟠 **`PENDIENTE_VALIDACION_TECNICA` es una puerta trasera**: tapar la cámara = "baja luz" = desbloqueo. Necesita cupo diario y alternativa obligatoria.
9. 🟠 **Faltan 6+ tablas** (apps_clasificadas, pasos_rutina, registro_rutina, concesiones_ocio, intentos_reto, eventos_auditoria, resumen_jornada) y varios enums están inconsistentes entre documentos.
10. 🟠 **El plan de fases actual no incluye el mecanismo de bloqueo en la Fase 1**, que es justamente el mayor riesgo técnico. Debe haber una Fase 0 de "spike" en dispositivo físico.

---

## 1. Auditoría de documentación y coherencia

### 1.1 Contradicciones entre documentos

| # | Tema | Contradicción | Corrección propuesta |
|---|------|---------------|----------------------|
| C-01 🔴 | Orden de reglas del Gatekeeper | `03-Arquitectura §4.1`: enfriamiento → ventana horaria → rutina+tareas → obligaciones → reto. `Prioridad Cuando Chocan…`: enfriamiento → modo estricto → rutina → obligación/focus → ventana+tareas → reto. | Una sola tabla canónica (ver §3.4) y eliminar la otra. Los otros documentos la **referencian**, no la copian. |
| C-02 🔴 | Alcance del bloqueo por Strike 3 | CU-09 / RF-13: bloquea **la app infractora**. Gatekeeper / precedencia: `BLOQUEO_ENFRIAMIENTO` es la regla global de máxima prioridad (bloquea **todo** el ocio). | Decidir. Recomendado: Strike 3 bloquea **toda la categoría ENTRETENIMIENTO + la app infractora** (si la infractora es un navegador NEUTRO, también se bloquea esa app). Si solo se bloquea la app, el usuario salta a otra. |
| C-03 🔴 | Cantidad de tareas nocturnas | CU-02 paso 2: "entre 3 y 5". CU-02 paso 4: "al menos una". RF-04: "3 a 5". | `min_tareas` y `max_tareas` configurables en el perfil (default 3/5). Validación en Kotlin. |
| C-04 🔴 | Modo Estricto | CU-02 FA-01: bloquea "hasta completar la planificación". RF-05: "hasta registrar **y cumplir** las tareas". Pero cumplir tareas ya es requisito normal → el modo estricto no añade nada. | Definir qué endurece. Propuesta: (a) bloquea ocio hasta registrar la lista, (b) ese día **no hay ventana de ocio antes de la hora X**, (c) Focus Timer en rigor `REINICIAR` en vez de `PAUSAR`, (d) se registra en `resumen_jornada`. |
| C-05 🟠 | Categorías de apps | CU-01: 3 categorías (Esenciales/Trabajo, Aprendizaje/Neutras, Entretenimiento). Modelo: 4 (ENTRETENIMIENTO, TRABAJO, APRENDIZAJE, NEUTRA). | 4 categorías: `ENTRETENIMIENTO`, `NEUTRA`, `TRABAJO`, `APRENDIZAJE` + **lista dura no bloqueable** fija en código (marcador, SMS, contactos, emergencias, launcher, System UI, teclados, ajustes, la propia app). |
| C-06 🟠 | Tipo de validación | Modelo: `CHECK`. DDL: `CONFIRMACION`. CU-02: "Confirmación con evidencia". | `FOCUS_TIMER`, `FOTO`, `UBICACION`, `CONFIRMACION`. Renombrar `FOTO_LUZ` → `FOTO` (la luz es un criterio, no el método). |
| C-07 🟠 | Estados de tarea | DDL: `PENDIENTE, EN_PROGRESO, VERIFICADA, POSPUESTA`. Flujo Focus Timer: añade `PAUSADA_POR_APP, LISTA_PARA_CIERRE, PENDIENTE_VALIDACION_TECNICA`; no tiene `POSPUESTA`. No existe `VENCIDA`. | **Separar estados de tarea y de sesión** (ver §3.2). `PAUSADA_POR_APP` y `LISTA_PARA_CIERRE` son de la **sesión**, no de la tarea. |
| C-08 🟠 | Estados de sesión de foco | Modelo: `COMPLETADA, INTERRUMPIDA`. DDL: `ACTIVA, COMPLETADA, CANCELADA`. | `ACTIVA, PAUSADA_POR_APP, LISTA_PARA_CIERRE, COMPLETADA, CANCELADA, ABANDONADA` (esta última si el proceso murió y no se retomó). |
| C-09 🟠 | Tipo de zona `TRANSITO` | DDL permite crear una zona `TRANSITO` con coordenadas. Pero tránsito = "fuera de Casa y de Empresa"; no es un lugar. | Quitar `TRANSITO` de `zonas_contexto.tipo_contexto`. Contexto derivado: `CASA`, `EMPRESA`, `TRANSITO` (salió de una zona conocida hace < N h en horario laboral) y `DESCONOCIDO` (fin de semana en un centro comercial ≠ tránsito). |
| C-10 🟠 | Sync en RN vs "trabajador en segundo plano" | `06`: `cloudSyncService.ts` en RN. `03 §4.3`: "trabajador en segundo plano". | Sync en Kotlin con `WorkManager` (restricción `NetworkType.CONNECTED`). RN solo muestra estado de sync. |
| C-11 🟠 | Sync bidireccional | ADR-002 menciona "manejo de estados locales frente a actualizaciones remotas". Todo lo demás describe **push unidireccional**. | Declarar en ADR-002: **push-only dispositivo → nube**; la nube nunca es fuente de verdad. Restauración en dispositivo nuevo = proceso manual explícito (fase posterior). |
| C-12 🟡 | `resumen_jornada` | Está en el modelo, no en el DDL. `apps_clasificadas` igual. | Añadir al DDL (§3.1). |
| C-13 🟡 | Naming | Mezcla `pausas_por_app` / `interrupciones_app`, `enfriamiento_hasta` / `bloqueado_hasta`, `tiempo_objetivo_min` / `minutos_requeridos`. Nombre del proyecto `proyecto-conciencia-tiempo` vs repo `RegTime`. | Un glosario único (§3.5) y renombrar en todos los documentos. |

### 1.2 Ambigüedades y requisitos incompletos

**A-01 🔴 Día lógico y zona horaria.** El usuario duerme 23:00–04:00. Si a las 00:30 abre Instagram, ¿es "hoy" o "mañana"? ¿Los strikes se reinician a medianoche o al despertar? ¿El check-in de las 22:15 crea tareas para `fecha + 1`?
→ **Corrección:** `fecha_logica = fecha(local_time − hora_despertar)`. Es decir, el día empieza a la `hora_despertar` del perfil y todo lo que ocurre entre 23:00 y 03:59 pertenece al día anterior. Todo timestamp se guarda como `INTEGER` epoch ms UTC + `tz_id` del dispositivo; `fecha_logica` se calcula al escribir y se guarda (para indexar). Un único `DayClock.kt` lo calcula; nadie más.

**A-02 🔴 Selección de perfil.** `perfiles_horarios.es_activo` es un booleano global, pero RF-01 habla de perfiles "por tipo de día" (L-V, fin de semana). No hay campo de días de la semana, y el cambio manual (CU-01 FA-01) no tiene caducidad.
→ **Corrección:** `perfiles_horarios.dias_semana` (bitmask, L=1…D=64) + tabla `override_perfil(fecha_logica, perfil_id, motivo)`. Perfil efectivo = override del día ?? perfil cuyo bitmask incluye el día. Override caduca solo al cambiar de día lógico. **Importante:** el check-in nocturno debe usar el perfil del **día siguiente** (su hora de despertar/ventanas).

**A-03 🔴 Política de desbloqueo de ocio.** CU-07: "tareas prioritarias del día verificadas". Gatekeeper.md: "tareas **críticas** verificadas". No hay campo `critica`. Si se exigen todas y una es "avanzar proyecto personal 21:00", nunca habrá ocio antes de las 21:00 — ¿es intencional?
→ **Corrección:** campo `tareas_diarias.requerida_para_ocio INTEGER` (el usuario marca cuáles en el check-in; mínimo 1). Regla: ocio solo si todas las `requerida_para_ocio = 1` están `VERIFICADA` (o `PENDIENTE_VALIDACION_TECNICA` aceptada, ver A-05).

**A-04 🟠 Obligaciones laborales "vencidas/críticas".** CU-06 FA-02 y RN-05 dependen de "hora límite" y "crítica", pero `tareas_diarias` no tiene `hora_limite` ni `prioridad`. Además no existe caso de uso para **crear una obligación durante el día** (el jefe te asigna algo a las 10:00) — el flujo de Focus Timer dice "asignada como obligación" sin CU.
→ **Corrección:** añadir `hora_limite INTEGER NULL`, `es_critica INTEGER`, `origen` (`CHECKIN_NOCTURNO`|`AD_HOC`). Nuevo **CU-11 "Registrar obligación ad-hoc"**: permitido en cualquier momento, nunca puede **quitar** tareas del día (anti-trampa), solo añadir.

**A-05 🟠 RN-06 vs anti-trampa (puerta trasera).** `PENDIENTE_VALIDACION_TECNICA` "no bloquea eternamente". Sin límite, el usuario tapa la cámara o apaga el GPS y desbloquea.
→ **Corrección:** (1) Máximo `K = 1` validación técnica pendiente aceptada por día para desbloqueo. (2) Debe ofrecerse **alternativa concreta** (p. ej. foto → Focus Timer de 5 min o reintento después de las 06:30). (3) Se registra en `eventos_auditoria` y aparece en métricas. (4) Para la rutina matutina: la foto con poca luz queda `PENDIENTE` sin bloquear la **fase productiva**, pero sí cuenta como requisito para ocio hasta que se complete (que es lo que CU-03 FA-01 sugiere, hazlo explícito).

**A-06 🟠 Inmutabilidad de la lista nocturna.** CU-02 "bloquea la lista". ¿Se puede editar a la mañana? ¿Borrar una tarea difícil?
→ **Corrección:** tras `hora_limite_noche` la lista queda sellada: se puede **añadir** y **posponer** (con motivo, máx. 1 por día, no aplica a `requerida_para_ocio`), pero no borrar ni bajar `minutos_requeridos`.

**A-07 🟠 Ventana nocturna contradictoria.** CU-02 paso 1: al abrir el check-in "bloquea temporalmente las apps de entretenimiento". `REGRESO_Y_NOCHE`: "ventana condicional de ocio". ¿El recordatorio de las 22:15 corta tu ocio?
→ **Corrección:** el check-in no bloquea nada por sí mismo; lo que pasa es que **a partir de `hora_limite_noche − 45 min` el ocio requiere haber hecho el check-in** (regla de Gatekeeper `CHECKIN_REQUERIDO`). Más simple y sin estado extra.

**A-08 🟠 Strikes: reinicio y escalado.** "Contador diario" pero tras el enfriamiento "reinicia ciclo". ¿Vuelve a 0? ¿Qué pasa en el strike 4? `BLOQUEO_EXTENDIDO_BLOQUE` = "resto del bloque horario", pero "bloque horario" no está definido.
→ **Corrección:** `ciclo_strike` dentro del día lógico. Ciclo 1: strikes 1,2,3 → enfriamiento `enfriamiento_min` (20–40). Tras el enfriamiento empieza ciclo 2 con **umbral 1**: la primera detección → bloqueo extendido hasta `fin_bloque`, donde `fin_bloque` = siguiente límite de franja del perfil (p. ej. 12:00, 17:00, 23:00) — definir franjas en el perfil, o usar simplemente "hasta el fin del día lógico". Reinicio total al cambiar de día lógico.

**A-09 🟠 Falsos positivos del detector.** No hay camino de corrección; contradice el espíritu de ADR-005.
→ **Corrección:** botón "fue un falso positivo" en la pantalla de advertencia: **no revierte el strike** (anti-trampa) pero lo marca (`eventos_strike.reportado_falso_positivo`) para ajustar el umbral más tarde. Umbral configurable.

**A-10 🟠 Reto de inglés: frecuencia y fallo.** El diagrama vuelve a `RETO_INGLES` cada vez que "vuelve a abrir" → un reto por cada apertura de Instagram = fricción alta (RNF-06). FA-02: tras el segundo intento, ¿se concede o no?
→ **Corrección:** un reto superado crea una **concesión** (`concesiones_ocio`) válida `N` minutos (configurable, p. ej. 30) o hasta el fin de la ventana. Fallo: intento 2 fallido → se muestra la respuesta, y se presenta un reto nuevo en modalidad `SELECCION` (múltiple opción, siempre resoluble). Nunca bucle infinito (RNF-07), nunca concesión sin acertar.

**A-11 🟠 Validación del reto en el lugar equivocado.** `notificarResultadoRetoIngles(retoId, aprobado)` → Kotlin **confía en el booleano que le manda JS**. Existe `EnglishChallengeEngine.kt` pero el contrato no lo usa.
→ **Corrección:** `solicitarReto(packageName)` → Kotlin devuelve el reto (sin la respuesta); `responderReto(retoId, respuesta, modalidad)` → Kotlin evalúa y crea la concesión. La voz se transcribe en RN/Kotlin y se envía el texto transcrito.

**A-12 🟡 "Morboso".** CU-09 lo menciona junto a desnudez, pero "morboso" (¿violencia, gore?) no es una clase estándar de modelos on-device.
→ **Corrección:** MVP solo `NSFW sexual/desnudez`. "Morboso/gore" queda como extensión futura con su propio ADR.

**A-13 🟡 Validación por foto de "cama tendida".** No existe un modelo on-device listo para "cama tendida". Lo que sí es trivial: **luminancia** (histograma), y **foto tomada en vivo** (CameraX, no galería).
→ **Corrección:** MVP: `FOTO` = foto en vivo + chequeo de luminancia + confirmación. Clasificación semántica = fase futura opcional. Actualizar ADR-003 para no prometerlo.

**A-14 🟡 CU-04 "con pantalla apagada".** Contar tiempo con pantalla apagada valida *ausencia de distracción*, no *trabajo*. Es un límite inherente; documentarlo como tal en RN-02 para no sobre-prometer.

**A-15 🟡 Configuraciones citadas pero sin campo.** "Intervalo anti-fatiga" (CU-06), "nivel de rigor pausa/reinicio" (CU-04), "nivel de inglés" (CU-08), "retos en tránsito habilitados" (CU-08), duración de concesión. Añadir a `perfiles_horarios` o a una tabla `ajustes` clave-valor.

**A-16 🟡 RNF-02 vs muestreo.** "Expulsión < 1–2 s tras la detección" no dice nada del intervalo de muestreo; con muestreo de 5 s, el contenido se ve 5 s. Especificar: **intervalo de muestreo ≤ 1,5 s en apps de riesgo** y **detección→expulsión ≤ 1 s**.

---

## 2. Riesgos técnicos en Android y mitigación

### 2.1 Detección de app en primer plano y bloqueo (núcleo de todo)

| Riesgo | Detalle | Mitigación |
|---|---|---|
| 🔴 `UsageStatsManager` por polling | Para lograr < 1 s hay que consultar cada 300–500 ms → batería y aún así eventos con retraso en algunos OEM. | **`AccessibilityService`** escuchando `TYPE_WINDOW_STATE_CHANGED`: latencia ~50–200 ms, cero polling. `UsageStatsManager.queryEvents` se queda solo para **métricas** (CU-10: minutos en entretenimiento). |
| 🔴 Cómo "bloquear" | Lanzar una Activity desde segundo plano está restringido desde Android 10. | Un `AccessibilityService` activo está exento. Secuencia: `performGlobalAction(GLOBAL_ACTION_HOME)` + `startActivity(BlockActivity)` con `FLAG_ACTIVITY_NEW_TASK`. |
| 🔴 Latencia de RN en el bloqueo | Una pantalla RN en frío puede tardar > 1 s (carga del bundle) → viola RNF-02. | **`BlockActivity` nativa en Kotlin** (Compose o XML, ligera): muestra motivo + pendientes + botón "Ir a completar" que abre la app RN en la ruta adecuada (deep link `regtime://pendientes`). El reto de inglés sí puede ser RN porque ya no es crítico en latencia. |
| 🟠 Bucle de bloqueo | Al lanzar BlockActivity, el servicio ve su propio paquete y el launcher → no debe re-evaluar sobre sí mismo. | Lista dura de paquetes ignorados (propio, launcher, systemui, IME). Debounce por paquete (300 ms). |
| 🟠 Multi-ventana / PiP / overlays de redes sociales | YouTube en PiP sigue reproduciéndose; burbujas de chat. | Escuchar también `TYPE_WINDOWS_CHANGED` y revisar `getWindows()`. Para PiP: tratar como app en primer plano. Fase posterior, documentar como limitación del MVP. |

### 2.2 Escaneo visual (CU-09)

| Riesgo | Detalle | Mitigación |
|---|---|---|
| 🔴 `MediaProjection` | Android 14+: el token es de un solo uso, consentimiento por sesión, se pierde al morir el proceso o reiniciar; chip de "grabando pantalla" permanente; FGS tipo `mediaProjection` obligatorio. Inviable "todo el día". | **`AccessibilityService.takeScreenshot()`** (API 30+, `android:canTakeScreenshot="true"`). Sin diálogo por sesión. Tiene limitación de frecuencia (del orden de un intento cada ~333 ms–1 s); suficiente. Requisito: **minSdk 30 (Android 11)**. |
| 🟠 Ventanas `FLAG_SECURE` | Apps bancarias, modo incógnito de Chrome devuelven error/negro. | Ignorar el fallo (no es strike). Registrar métrica `scan_fallido_secure`. Nota: el incógnito queda fuera del escaneo — limitación conocida. |
| 🟠 Batería y temperatura | Inferencia a 1 fps todo el día = calor y batería (RNF-01). | (1) Escanear **solo** apps de una lista de riesgo (navegadores, redes sociales, galería, mensajería) y solo con pantalla encendida. (2) Saltar frames sin cambios (hash perceptual de una miniatura 32×32). (3) Reducir a 224×224 antes de inferir. (4) LiteRT (TFLite) con delegado GPU/NNAPI y fallback CPU. (5) Bajar frecuencia si `PowerManager.thermalStatus ≥ MODERATE` o batería < 15 %. |
| 🟠 Modelo | Precisión vs tamaño. | Spike con un clasificador NSFW abierto basado en MobileNet (≤ 10 MB, licencia permisiva — verificar). Medir en el dispositivo real: latencia p95, falsos positivos en un set personal. Umbral configurable. |
| 🟠 Privacidad del frame | ADR-003 exige descarte inmediato. | El `Bitmap` vive solo en el scope de la inferencia, `recycle()` en `finally`, nunca se escribe a disco ni se loguea. Test que verifique que no hay escritura en `filesDir`/`cacheDir`. |

### 2.3 Ciclo de vida, servicios y OEM

| Riesgo | Detalle | Mitigación |
|---|---|---|
| 🔴 Muerte del proceso por OEM | Xiaomi/MIUI, Huawei, Oppo, Vivo, Samsung matan servicios agresivamente; algunos desactivan el `AccessibilityService` tras matarlo. | (1) Onboarding con: exclusión de optimización de batería (`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`), guía de "autoinicio" según fabricante. (2) **Health-check**: `WorkManager` periódico (15 min) que verifica que el servicio de accesibilidad está habilitado; si no, notificación de alta prioridad + evento `PROTECCION_DEGRADADA`. (3) Probar en **tu** teléfono desde la Fase 0. |
| 🔴 Estado en memoria perdido | Si el proceso muere a mitad de un Focus Timer o enfriamiento, el estado en RAM desaparece. | **Ningún estado crítico vive solo en memoria.** Focus: se persisten los *intervalos* (`inicio_intervalo`), no un contador. Enfriamiento: se persiste `bloqueado_hasta`. Al reiniciar el proceso se reconstruye todo desde SQLite. |
| 🟠 Foreground Services Android 14/15 | Tipo obligatorio; `dataSync` limitado a 6 h/24 h en Android 15; arrancar FGS desde segundo plano está restringido desde Android 12. | El monitoreo continuo lo hace el **AccessibilityService** (el sistema lo mantiene ligado; no necesita FGS). FGS solo para **Focus Timer** (tipo `specialUse` con justificación) y únicamente mientras haya una sesión activa — se inicia desde la UI (primer plano), no desde segundo plano. Sync: `WorkManager` (sin FGS). |
| 🟠 Reinicio del teléfono | Las geocercas **se borran** al reiniciar (y al desactivar ubicación); las alarmas también. | `BootReceiver` (`RECEIVE_BOOT_COMPLETED`) re-registra geocercas y alarmas; también al recibir `PROVIDERS_CHANGED`. |
| 🟠 Alarmas exactas | `SCHEDULE_EXACT_ALARM` no viene concedido por defecto en Android 14+. | **Diseño perezoso:** las reglas horarias se evalúan *al momento del evento* comparando con la hora (no se necesita alarma para "pasar a modo estricto a las 23:00"). Las alarmas solo sirven para **notificaciones** (recordatorio 22:15), donde ±5 min con `setAndAllowWhileIdle` es aceptable. Si quieres exactitud: pedir el permiso especial (app personal, no hay problema de política). |

### 2.4 Permisos sensibles

Matriz (pedir **progresivamente** por fase, no todos en CU-01 como dice su precondición):

| Permiso | Para | Fase |
|---|---|---|
| `BIND_ACCESSIBILITY_SERVICE` (ajuste manual) | Detección de app + bloqueo + capturas | 1 |
| `POST_NOTIFICATIONS` (13+) | Recordatorios, FGS | 1 |
| `QUERY_ALL_PACKAGES` o `<queries>` con intent `LAUNCHER` | Listar apps para clasificarlas (Android 11 visibilidad de paquetes) | 1 |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Supervivencia | 1 |
| `RECEIVE_BOOT_COMPLETED` | Re-registro | 1 |
| `PACKAGE_USAGE_STATS` (acceso especial) | Métricas de uso | 2/5 |
| `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_SPECIAL_USE` | Focus Timer | 2 |
| `ACCESS_FINE_LOCATION` + `ACCESS_BACKGROUND_LOCATION` (paso separado, Android 11+ envía a Ajustes) | Geocercas y SSID Wi-Fi | 3 |
| `ACCESS_WIFI_STATE`, `ACCESS_NETWORK_STATE` | Contexto por Wi-Fi | 3 |
| `RECORD_AUDIO` | Reto por voz | 4 |
| `CAMERA` | Foto de rutina | 4+ |
| `SCHEDULE_EXACT_ALARM` (opcional) | Recordatorios exactos | opcional |

⚠️ **Android 13+ "Ajustes restringidos"**: si instalas el APK fuera de Play Store (sideload), Android **no deja activar el servicio de accesibilidad** hasta que en *Info de la app → ⋮ → Permitir ajustes restringidos*. El onboarding debe explicarlo con pasos. Ya que es app personal, **recomiendo distribución por sideload** (las políticas de Play para Accessibility y ubicación en segundo plano te rechazarían este uso).

**Revocación en caliente:** el usuario (tú en un momento de debilidad) puede desactivar la accesibilidad. No intentes impedirlo con Device Admin/Device Owner (complejidad alta, frágil). En su lugar: detectar (`AccessibilityManager` listener + health-check), registrar `evento_auditoria(MANIPULACION)` y **penalizar el día siguiente** (modo estricto automático). Es "fricción y consecuencia", no prisión.

### 2.5 Manipulación del reloj (anti-trampa)

Cambiar la hora del sistema adelantaría la ventana de ocio o terminaría el enfriamiento.
- Duraciones (Focus, enfriamiento, concesión): medir con `SystemClock.elapsedRealtime()`; guardar ambos (`*_elapsed` y `*_wall`).
- Escuchar `ACTION_TIME_CHANGED` / `ACTION_TIMEZONE_CHANGED` → evento de auditoría y recalcular.
- Tras reinicio (`elapsedRealtime` vuelve a 0): usar wall clock pero con `bootCount` (`Settings.Global.BOOT_COUNT`) para detectar el reinicio y aplicar la regla conservadora (el enfriamiento no puede terminar antes de su `bloqueado_hasta_wall`).

### 2.6 Contexto (ubicación / Wi-Fi)

| Riesgo | Mitigación |
|---|---|
| Geofencing (Play Services) tarda **minutos** en disparar y puede fallar en interiores. | **Wi-Fi como señal primaria** (instantánea, casi gratis) mediante `ConnectivityManager.registerNetworkCallback` (vive mientras el proceso del AccessibilityService esté vivo). Geocerca como señal secundaria/confirmación. |
| Leer SSID requiere ubicación concedida y activada; si no, `<unknown ssid>`. API 31+: `NetworkCapabilities.getTransportInfo()` con `FLAG_INCLUDE_LOCATION_INFO`. | Si el SSID es desconocido → contexto `DESCONOCIDO`, **nunca** `EMPRESA` por defecto. |
| Validación de tarea `UBICACION` sin fix GPS reciente. | `getCurrentLocation(PRIORITY_HIGH_ACCURACY)` con timeout 15 s al pulsar "completar"; si falla → RN-06 (`PENDIENTE_VALIDACION_TECNICA` con reintento), no rechazo. |
| Spoofing (apps de ubicación falsa). | `Location.isMock()` (API 31+) → rechazar y auditar. |
| Mapa de estados contextuales mezcla **tiempo** y **lugar** (`DESPERTAR_CASA`, `REGRESO_Y_NOCHE`). | Separar dos dimensiones ortogonales: `Contexto ∈ {CASA, EMPRESA, TRANSITO, DESCONOCIDO}` y `FranjaHoraria ∈ {DESCANSO, MAÑANA, JORNADA, TARDE_NOCHE}` (derivada del perfil). El Gatekeeper combina ambas. Elimina estados duplicados. |

### 2.7 Sincronización offline

| Riesgo | Mitigación |
|---|---|
| 🔴 **Actualización perdida con `synced` booleano**: se sube la fila v1, mientras tanto se modifica a v2, la respuesta llega y se marca `synced=1` → v2 nunca se sube. | Columna `version INTEGER` incrementada en cada UPDATE. Marcar sincronizado con `UPDATE … SET synced_version = :v WHERE id = :id AND version = :v`. Pendiente = `version > synced_version`. |
| Reintentos duplican filas en Postgres. | IDs **UUIDv7** generados en el dispositivo + `INSERT … ON CONFLICT (id) DO UPDATE` (upsert idempotente). |
| Borrados no se propagan. | Borrado lógico `deleted_at` (tombstone). |
| Clave de Supabase embebida en el APK. | Supabase Auth (un usuario: tú) + **RLS** `user_id = auth.uid()` en todas las tablas. Nunca la `service_role` key en el móvil. Neon no ofrece esto de forma tan directa → **elegir Supabase** y cerrar la ambigüedad "Supabase / Neon" en ADR-004. |
| Cuotas del plan gratuito / proyecto pausado por inactividad (Supabase pausa proyectos gratuitos inactivos). | Lotes de ≤ 500 filas, backoff exponencial de WorkManager; el sync diario evita la pausa por inactividad; la app nunca depende de que la nube responda. |
| Sync de datos sensibles. | No sincronizar nunca frames (ya garantizado) ni coordenadas precisas de casa si no hace falta para analítica (redondear o excluir `zonas_contexto` del sync). |

---

## 3. Modelo de datos y contrato RN ↔ Kotlin

### 3.1 Huecos en el modelo (tablas faltantes)

| Tabla nueva | Por qué | Columnas clave |
|---|---|---|
| `apps_clasificadas` | Está en el modelo, falta en DDL. RF-02. | `package_name PK, etiqueta, categoria, es_riesgo_visual, updated_at` |
| `pasos_rutina` (plantilla) | `validarPasoRutina(pasoId)` referencia un `pasoId` que no existe en ninguna tabla. | `id, perfil_id, orden, nombre, tipo_validacion, segundos_minimos, activo` |
| `registro_rutina` (por día) | Saber qué hábito se completó hoy y cómo. | `id, fecha_logica, paso_id, estado, metodo_usado, completado_en, motivo_alternativa` |
| `concesiones_ocio` | El estado `OCIO_HABILITADO` necesita duración y alcance (A-10). | `id, fecha_logica, package_name NULL (=todas), desde, hasta, origen (RETO/VENTANA), reto_id` |
| `intentos_reto` | `retos_ingles` mezcla banco de vocabulario y resultados; CU-10 necesita historial. | `id, reto_id, ocurrido_en, modalidad, respuesta_normalizada, aprobado, package_solicitado` |
| `eventos_auditoria` | RNF-08 exige traza de cada transición con timestamp y motivo; no hay tabla. | `id, ocurrido_en, fecha_logica, tipo, entidad, entidad_id, de_estado, a_estado, motivo, payload_json` |
| `resumen_jornada` | Está en el modelo, falta en DDL. Es un **snapshot de cierre**, no fuente de verdad en vivo. | `fecha_logica PK, perfil_id, checkin_a_tiempo, rutina_ok, tareas_verificadas, tareas_totales, minutos_foco, strikes, modo_estricto, manipulaciones` |
| `override_perfil` | A-02. | `fecha_logica PK, perfil_id, motivo` |
| `zonas_wifi` | Una zona puede tener varios SSID (2.4 GHz / 5 GHz, oficina con varios AP). | `zona_id, ssid` |
| `recordatorios_obligacion` | El intervalo anti-fatiga (CU-06) requiere saber cuándo se avisó por última vez. | `id, tarea_id, mostrado_en, respuesta (SI/AUN_NO/POSPONER)` |

**Columnas faltantes en tablas existentes:**
- `perfiles_horarios`: `dias_semana`, `min_tareas`, `max_tareas`, `rigor_focus` (`PAUSAR`/`REINICIAR`), `intervalo_recordatorio_min`, `duracion_concesion_min`, `CHECK (enfriamiento_min_strike3 BETWEEN 20 AND 40)`.
- `tareas_diarias`: `requerida_para_ocio`, `es_critica`, `hora_limite`, `origen`, `nota_cierre`, `apps_permitidas_json` (lista blanca del Focus, hoy solo existe como parámetro del comando), `evidencia_json` (resultado de luz/ubicación, sin imagen), `version`, `deleted_at`. Quitar `minutos_requeridos DEFAULT 0` para `FOCUS_TIMER` → `CHECK (tipo_validacion <> 'FOCUS_TIMER' OR minutos_requeridos > 0)`. Igual para `UBICACION` ↔ `zona_requerida_id NOT NULL`.
- `sesiones_foco`: `fecha_logica`, `updated_at`, `version`. Y una tabla hija `intervalos_foco(sesion_id, inicio_elapsed, fin_elapsed, inicio_wall, fin_wall, valido)` → `segundos_validos` se **deriva** (y se cachea), así sobrevive a la muerte del proceso.
- `eventos_strike`: `fecha_logica`, `ciclo`, `puntuacion_modelo`, `reportado_falso_positivo`, `bloqueado_hasta_elapsed`.
- **Todas las tablas sincronizables**: `created_at`, `updated_at` (INTEGER epoch ms), `version`, `synced_version`, `deleted_at`. Sustituir `TEXT` de fechas por `INTEGER` (más barato de comparar, sin ambigüedad de formato/TZ) salvo `fecha_logica TEXT 'YYYY-MM-DD'`.
- **Índices**: `tareas_diarias(fecha_logica, estado)`, `eventos_strike(fecha_logica)`, `sesiones_foco(tarea_id)`, `(version > synced_version)` vía índice parcial `WHERE version > synced_version` en cada tabla.
- **SQLite**: `PRAGMA foreign_keys = ON` (Room lo hace por defecto con `@ForeignKey`), `journal_mode = WAL`. Usar **Room** con migraciones versionadas y `exportSchema = true` (el DDL.sql pasa a ser generado/verificado contra el schema de Room).

### 3.2 Estados normalizados

**Tarea** (`tareas_diarias.estado`):
```
PENDIENTE ──iniciar focus──► EN_PROGRESO ──sesión COMPLETADA──► VERIFICADA
    │                              │
    ├──validación UBICACION/CONFIRMACION/FOTO ok──────────────► VERIFICADA
    ├──fallo de sensor (RN-06, cupo disponible)──► PENDIENTE_VALIDACION_TECNICA ──reintento ok──► VERIFICADA
    ├──posponer (máx 1/día, no requerida_para_ocio)──► POSPUESTA
    └──hora_limite superada (perezoso)──► VENCIDA ──completar──► VERIFICADA (tardía, marcada)
```
**Sesión de foco** (`sesiones_foco.estado`): `ACTIVA ⇄ PAUSADA_POR_APP → LISTA_PARA_CIERRE → COMPLETADA` · `ACTIVA|PAUSADA → CANCELADA` (usuario) · `→ ABANDONADA` (proceso muerto > X min sin retomar). En rigor `REINICIAR`, abrir una app prohibida cierra el intervalo como `valido = 0` y resetea el acumulado.

**Fase del día** (derivada, NO persistida): `CHECKIN_PENDIENTE_ESTRICTO → RUTINA_PENDIENTE → PRODUCTIVA → OCIO_DISPONIBLE`. `RETO_INGLES_DESBLOQUEO` **no es un estado del día** (como está en Gatekeeper.md), es una interacción por intento de acceso que produce una `concesion_ocio`.

### 3.3 Dependencias entre módulos (sin ciclos)

Riesgo de ciclo actual: `FocusTimerService` y `AppUsageWatcher` consultan la app activa y bloquean; el Gatekeeper evalúa "sesión de Focus activa"; el Focus consulta al Gatekeeper para saber qué bloquear → ciclo y doble bloqueo.

Grafo propuesto (las flechas = "depende de"):
```
GuardAccessibilityService ──► ForegroundAppMonitor (evento: app X en frente)
                                      │
                                      ▼
                              AccessPolicy (orquestador)
                                      │ construye
                                      ▼
                             DaySnapshotRepository ──► Room DAOs
                                      │                  ▲
                                      ▼                  │ (escriben)
                              GatekeeperEngine        StrikeManager, FocusSessionManager,
                              (función pura)          ChallengeEngine, ContextTracker, DayClock
                                      │
                                      ▼
                         Decision(PERMITIR | BLOQUEAR(motivo) | PEDIR_RETO | PAUSAR_FOCUS)
                                      │
                                      ▼
                               BlockActivity / FocusSessionManager.pausar()
```
Reglas: los *managers* **escriben** hechos en la BD y **nunca** llaman al Gatekeeper. El Gatekeeper **solo lee** un `DaySnapshot` inmutable. Un único `AccessPolicy` ejecuta la decisión. Resultado: sin ciclos, y el Gatekeeper es 100 % testeable en JVM sin Android.

### 3.4 Precedencia canónica (para `GatekeeperEngine`)

Se evalúa en este orden y **la primera regla que aplique decide**:

| # | Regla | Aplica a | Resultado |
|---|---|---|---|
| 0 | Paquete en lista dura no bloqueable | todo | PERMITIR |
| 1 | Enfriamiento/bloqueo extendido por strikes activo | ENTRETENIMIENTO + app infractora | BLOQUEAR(`ENFRIAMIENTO`, hasta) |
| 2 | Sesión de Focus activa y app ∉ lista blanca | todo excepto ESENCIAL/lista dura | PAUSAR_FOCUS + BLOQUEAR(`FOCUS`) |
| 3 | Franja `DESCANSO` (23:00–despertar) | ENTRETENIMIENTO | BLOQUEAR(`HORARIO_DESCANSO`) |
| 4 | Check-in de anoche faltante (modo estricto) | ENTRETENIMIENTO | BLOQUEAR(`CHECKIN_PENDIENTE`) |
| 5 | Rutina matutina incompleta | ENTRETENIMIENTO | BLOQUEAR(`RUTINA_PENDIENTE`) |
| 6 | Obligación crítica vencida | ENTRETENIMIENTO | BLOQUEAR(`OBLIGACION_VENCIDA`) |
| 7 | Fuera de ventana de ocio del perfil | ENTRETENIMIENTO | BLOQUEAR(`FUERA_DE_VENTANA`) |
| 8 | Contexto `EMPRESA` | ENTRETENIMIENTO | BLOQUEAR(`CONTEXTO_LABORAL`) |
| 9 | Tareas `requerida_para_ocio` sin verificar | ENTRETENIMIENTO | BLOQUEAR(`TAREAS_PENDIENTES`, lista) |
| 10 | Pasado `hora_limite_noche − 45 min` y check-in de hoy sin hacer | ENTRETENIMIENTO | BLOQUEAR(`CHECKIN_REQUERIDO`) |
| 11 | Concesión vigente para el paquete | ENTRETENIMIENTO | PERMITIR |
| 12 | Reto de inglés habilitado | ENTRETENIMIENTO | PEDIR_RETO |
| 13 | — | — | PERMITIR |

`Decision` devuelve **todos** los motivos incumplidos (no solo el primero) para que la pantalla de bloqueo muestre la lista completa de pendientes (CU-07 FA-01).

### 3.5 Contrato RN ↔ Kotlin corregido

Principios:
1. **TurboModule con Codegen** (New Architecture, por defecto en RN reciente): un `NativeGuardModule.ts` tipado genera la interfaz Kotlin → el contrato es código, no un documento.
2. **Kotlin es la fuente de verdad; los eventos son solo "invalidaciones"**. Si RN no está vivo, los eventos se pierden — por eso RN siempre hace *pull* (`getEstadoDia()`) al montar y al volver a primer plano (`AppState`), y usa los eventos solo para refrescar.
3. Errores tipados: `Promise.reject(code, message)` con códigos fijos (`E_VALIDACION`, `E_PERMISO`, `E_REGLA`, `E_NO_ENCONTRADO`).
4. Payloads tipados (no `json: string`).
5. Nombres en un solo idioma.

**Comandos (RN → Kotlin)**

| Comando | Fase | Nota |
|---|---|---|
| `getEstadoDia(): EstadoDia` | 1 | fase, contexto, motivos de bloqueo, strikes, enfriamientoHasta, conteos |
| `getEstadoPermisos(): Permisos` / `abrirAjustePermiso(tipo)` | 1 | **faltaba**; sin esto no hay onboarding |
| `listarAppsInstaladas()` / `clasificarApps(lista)` | 1 | **faltaba** (RF-02) |
| `guardarPerfil(perfil)` / `listarPerfiles()` / `forzarPerfilHoy(perfilId)` | 1 | override de CU-01 FA-01 |
| `getPasosRutina()` / `completarPasoRutina(pasoId, evidencia)` | 1 | reemplaza `validarPasoRutina` |
| `registrarCheckin(tareas)` / `getTareas(fechaLogica)` | 1 | Kotlin valida min/max y sellado |
| `agregarTareaAdHoc(tarea)` / `posponerTarea(id, motivo)` | 2 | CU-11 nuevo |
| `completarTarea(id, evidencia)` | 2 | CONFIRMACION / UBICACION / FOTO; Kotlin decide si pasa |
| `iniciarFocus(tareaId)` / `pausarFocus()` / `cancelarFocus()` / `cerrarFocus(nota)` | 2 | la lista blanca sale de la tarea, no del parámetro |
| `responderRecordatorio(tareaId, respuesta)` | 2 | CU-06 |
| `guardarZonas(zonas)` / `getContexto()` | 3 | |
| `solicitarReto(packageName)` / `responderReto(retoId, respuesta, modalidad)` | 4 | reemplaza `notificarResultadoRetoIngles` |
| `getMetricas(rango)` | 5 | lectura agregada desde Room |
| `getEstadoSync()` / `forzarSync()` | 5 | reemplaza `obtenerLoteSinSincronizar` (el sync ya no está en RN) |
| `reportarFalsoPositivo(strikeId)` | 6 | |

**Eventos (Kotlin → RN)**

| Evento | Payload |
|---|---|
| `onEstadoDiaCambiado` | `{ fase, motivos[] }` (invalidación) |
| `onContextoCambiado` | `{ contexto, fuente: WIFI|GEOFENCE }` |
| `onFocusActualizado` | `{ sesionId, estado, segundosValidos }` — throttle 1/s solo mientras la pantalla RN de Focus esté montada |
| `onTareaCambiada` | `{ tareaId, estado }` — **faltaba** |
| `onRecordatorioObligacion` | `{ tareaId }` |
| `onStrike` | `{ numero, ciclo, packageName, bloqueadoHasta? }` |
| `onPermisosCambiados` / `onProteccionDegradada` | `{ faltantes[] }` — **faltaba** |
| `onCambioDiaLogico` | `{ fechaLogica }` — **faltaba** |

---

## 4. Plan de arranque de implementación (MVP por fases)

Cambio clave frente a `06 §3`: **el bloqueo es el núcleo y el mayor riesgo, va primero**; el escáner visual (riesgo alto, módulo independiente) va al final pero con un *spike* temprano opcional; el sync es simple y va antes de lo visual.

### Fase 0 — Spikes de riesgo en tu teléfono real (3–5 días)
Objetivo: descartar los riesgos que invalidarían la arquitectura antes de escribir features.
1. Proyecto RN (New Architecture) + módulo Kotlin vacío con un TurboModule `ping()`.
2. `AccessibilityService` mínimo: loguea el paquete en primer plano; mide latencia; lanza una `BlockActivity` nativa al abrir una app de prueba. Verificar: **< 500 ms**, funciona con la app RN cerrada, sobrevive una noche con pantalla apagada, comportamiento con "ajustes restringidos" del sideload.
3. (Opcional, ½ día) `takeScreenshot()` desde el servicio + inferencia de un modelo NSFW en LiteRT → medir ms/frame y temperatura. Si falla, se sabe ya y se replantea ADR-003.
4. Resultado: actualizar ADR-001/003 con los números medidos. Definir `minSdk = 30`, `targetSdk` = el último.

### Fase 1 — Núcleo: día lógico, perfiles, check-in, rutina y Gatekeeper (2–3 semanas)
Valor: desde aquí la app **ya bloquea entretenimiento hasta hacer check-in y rutina**.

**Kotlin** (`android/app/src/main/java/com/regtime/`):
```
core/time/DayClock.kt                 # fecha lógica, elapsedRealtime, franjas
core/time/Clock.kt                    # interfaz inyectable (tests)
data/db/AppDatabase.kt                # Room v1, exportSchema
data/db/entities/{Perfil, AppClasificada, Tarea, PasoRutina, RegistroRutina,
                  Concesion, EventoAuditoria}.kt
data/db/dao/*.kt
data/repo/DaySnapshotRepository.kt    # arma el snapshot inmutable
domain/gatekeeper/DaySnapshot.kt
domain/gatekeeper/Decision.kt         # + ReasonCode enum
domain/gatekeeper/GatekeeperEngine.kt # función pura, tabla §3.4 (reglas 0,3,4,5,7,9,10,11,13)
domain/access/AccessPolicy.kt         # orquesta decisión → acción
platform/monitor/GuardAccessibilityService.kt
platform/monitor/ForegroundAppMonitor.kt
platform/block/BlockActivity.kt       # pantalla nativa con motivos + deep link
platform/permissions/PermissionChecker.kt
platform/system/BootReceiver.kt
platform/system/HealthCheckWorker.kt  # WorkManager 15 min
bridge/GuardModule.kt, GuardPackage.kt, GuardEvents.kt
res/xml/accessibility_service_config.xml
test/.../GatekeeperEngineTest.kt       # tabla de casos: cada regla + combinaciones
test/.../DayClockTest.kt               # 23:59, 00:30, 03:59, 04:00, cambio de perfil L-V→sábado
```
**React Native** (`src/`):
```
native/NativeGuardModule.ts           # spec Codegen (el contrato)
native/types.ts                       # EstadoDia, Tarea, Perfil, ReasonCode…
native/useEstadoDia.ts                # pull al montar/AppState + eventos como invalidación
screens/OnboardingPermisosScreen.tsx  # accesibilidad, notificaciones, batería, ajustes restringidos
screens/ClasificarAppsScreen.tsx
screens/PerfilScreen.tsx
screens/CheckInNocturnoScreen.tsx
screens/RutinaMatutinaScreen.tsx      # solo CONFIRMACION + temporizador corto (sin foto)
screens/HomeEstadoScreen.tsx          # fase del día + pendientes
navigation/linking.ts                 # deep links desde BlockActivity
```
Fuera de alcance en Fase 1: foto, ubicación, inglés, strikes, sync. El ocio, cuando las condiciones se cumplen, se concede directo.

**Criterio de salida:** una semana usándola tú mismo sin que el servicio muera ni haya bloqueos falsos; `GatekeeperEngineTest` en verde.

### Fase 2 — Focus Timer y obligaciones laborales (2 semanas)
`FocusSessionManager.kt` (intervalos persistidos), `FocusForegroundService.kt` (solo notificación con cronómetro, tipo `specialUse`), regla 2 del Gatekeeper, rigor PAUSAR/REINICIAR, `completarTarea` para CONFIRMACION, tareas ad-hoc (CU-11), `hora_limite` + `VENCIDA` (regla 6), recordatorios con intervalo anti-fatiga (CU-06), modo estricto completo (C-04). Pantalla `FocusTimerScreen.tsx`. Tests: muerte del proceso a mitad de sesión → reanuda con segundos correctos.

### Fase 3 — Contexto Wi-Fi → Geocercas (1–2 semanas)
Primero Wi-Fi (`ConnectivityManager` callback, `zonas_wifi`), luego geocercas (Play Services) como confirmación. `ContextTracker.kt`, regla 8, tareas `UBICACION` con `isMock()`. Permiso de ubicación en segundo plano en paso separado.

### Fase 4 — Retos de inglés (1–2 semanas)
Banco semilla (JSON en assets, ~300 términos de tecnología/trabajo) → `retos_ingles`. Modalidades en orden: `SELECCION` → `ESCRITURA` (normalización: minúsculas, sin tildes, Levenshtein ≤ 1) → `VOZ` (SpeechRecognizer con `EXTRA_PREFER_OFFLINE`; si no hay paquete de idioma offline, la modalidad se oculta). `concesiones_ocio` con duración. Repetición espaciada simple (Leitner) usando `intentos_reto`. Foto de rutina con CameraX + luminancia también aquí si quieres.

### Fase 5 — Sync y Dashboard (1–2 semanas)
`SyncWorker.kt` (WorkManager, lotes, upsert, `version/synced_version`), Supabase con Auth + RLS, esquema Postgres espejo (migraciones SQL versionadas en `supabase/migrations/`). `resumen_jornada` calculado al cambiar de día lógico. `DashboardImpactoScreen.tsx` leyendo de Room vía `getMetricas` (no de la nube: offline-first también para métricas).

### Fase 6 — Escáner visual y strikes (2–3 semanas)
`VisualGuard.kt` (takeScreenshot → downscale → hash → LiteRT → descarte), solo apps `es_riesgo_visual`, throttling térmico/batería, `StrikeManager.kt` (ciclos, enfriamiento con elapsedRealtime, bloqueo extendido), regla 1 del Gatekeeper, `BloqueoStrikeScreen` (puede ser la misma `BlockActivity` con otro motivo), reporte de falso positivo.

---

## 5. Cambios concretos a aplicar en la documentación

1. **SRS**: añadir RN-07 (día lógico), RN-08 (sellado de lista nocturna), RN-09 (cupo de validación técnica), RN-10 (concesión de ocio con duración), RN-11 (manipulación → modo estricto al día siguiente); precisar RNF-02 (muestreo ≤ 1,5 s); minSdk 30.
2. **Casos de uso**: CU-01 precondición → permisos progresivos; CU-02 unificar 3–5 y definir modo estricto; CU-07 política `requerida_para_ocio`; CU-08 concesión y fallo; CU-09 alcance del strike 3 y ciclos; **nuevo CU-11** (obligación ad-hoc) y **CU-12** (onboarding de permisos y recuperación de protección degradada).
3. **Arquitectura §4.1** → referenciar la tabla de precedencia única. §4.3 → sync en Kotlin/WorkManager con versionado.
4. **ADR-002**: push-only. **ADR-003**: `takeScreenshot` en vez de MediaProjection; foto = luminancia (no semántica en MVP). **ADR-004**: elegir Supabase. **Nuevo ADR-006**: AccessibilityService como mecanismo único de detección/bloqueo/captura y distribución por sideload. **Nuevo ADR-007**: Gatekeeper como función pura sobre snapshot (estados derivados, no persistidos).
5. **Modelo de datos / DDL**: aplicar §3.1 (tablas y columnas), enums de §1.1 y §3.2, `INTEGER` para timestamps, `version/synced_version/deleted_at`, índices y CHECKs.
6. **Flujos de estado**: separar estados de tarea vs sesión; sacar `RETO_INGLES_DESBLOQUEO` de los estados del día; separar contexto geográfico de franja horaria.
7. **Contrato**: reemplazar `06 §2` por §3.5 de este documento; `06 §3` por §4.

---

## 6. Estado de aplicación de las correcciones

| Corrección | Documento actualizado | Estado |
|---|---|---|
| Nombres de archivo normalizados (kebab-case, sin `:` ni espacios) | todo `Documentation/` | ✅ Aplicado |
| Glosario, día lógico, RN-07…RN-12, RNF-09/10, RF-15/16, minSdk 30 | `04-srs.md` | ✅ Aplicado |
| C-02, C-03, C-04, A-03…A-11; CU-11 y CU-12 | `02-casos-de-uso.md` | ✅ Aplicado |
| Estado derivado, monitor único, BlockActivity nativa, sync en Kotlin | `03-arquitectura-alto-nivel.md` | ✅ Aplicado |
| ADR-002 push-only, ADR-003 takeScreenshot, ADR-004 Supabase, ADR-005 cupo | `ADR/ADR-002…005` | ✅ Aplicado |
| ADR-006 AccessibilityService, ADR-007 Gatekeeper puro | `ADR/ADR-006`, `ADR/ADR-007` | ✅ Aplicado |
| Convenciones, catálogo de entidades, estados | `05-modelo-de-datos.md` | ✅ Aplicado |
| Enums, timestamps, versionado, CHECKs, índices + 12 tablas nuevas | `sql/DDL.sql` (validado en SQLite 3.46) | ✅ Aplicado |
| Precedencia canónica, fase derivada, tarea vs sesión, contexto vs franja, ciclos de strikes | `flujo_estado/*` | ✅ Aplicado |
| Contrato tipado y plan por fases | `06-estructura-y-contrato-rn-kotlin.md` | ✅ Aplicado |
| Medir latencia, supervivencia y rendimiento del modelo en el teléfono real | ADR-003 / ADR-006 | ⏳ Pendiente (Fase 0) |
