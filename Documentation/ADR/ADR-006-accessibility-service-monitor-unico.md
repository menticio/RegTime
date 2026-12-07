# ADR-006: AccessibilityService como Mecanismo Único de Detección, Bloqueo y Captura
**Estado:** Aceptado (pendiente de validar en el spike de la Fase 0)

**Contexto:** El sistema debe detectar la app en primer plano e interceptarla en < 1 s, capturar la pantalla durante todo el día para la protección visual, y sobrevivir a las restricciones de segundo plano de Android 12–15 y de los fabricantes. La documentación inicial proponía `UsageStatsManager` + `MediaProjection` + varios servicios en primer plano, con dos componentes (`FocusTimerService` y `AppUsageWatcher`) vigilando la app activa en paralelo.

**Decisión:**
- Un único `GuardAccessibilityService`:
  - Detección de app en primer plano por eventos `TYPE_WINDOW_STATE_CHANGED` (sin polling).
  - Bloqueo: `performGlobalAction(GLOBAL_ACTION_HOME)` + lanzamiento de `BlockActivity` nativa (el servicio de accesibilidad está exento de las restricciones de inicio de Activities en segundo plano).
  - Captura de pantalla con `takeScreenshot()` (`android:canTakeScreenshot="true"`), lo que fija `minSdk = 30`.
- `UsageStatsManager` se usa solo para métricas (CU-10).
- Un servicio en primer plano (tipo `specialUse`) solo existe mientras hay una sesión de Focus activa, iniciado desde la UI, para mostrar la notificación del cronómetro. El conteo no depende de él.
- Distribución personal por **sideload**. El onboarding (CU-12) guía la opción "Permitir ajustes restringidos" de Android 13+.
- Supervivencia: exclusión de optimización de batería, guía de inicio automático por fabricante, `HealthCheckWorker` cada 15 min y registro de `MANIPULACION` si el servicio se desactiva (RN-11). No se usa Device Admin ni Device Owner.

**Alternativas consideradas:**
- `UsageStatsManager` por polling: para < 1 s requiere consultas cada 300–500 ms, con coste de batería y eventos retrasados en algunos fabricantes.
- `MediaProjection`: consentimiento por sesión en Android 14+, se pierde al morir el proceso, indicador de grabación permanente.
- Overlay `SYSTEM_ALERT_WINDOW` como bloqueo: viable, pero una Activity es más simple de mantener y accesible.
- Device Owner / Device Admin para impedir la desinstalación: complejidad alta y frágil; el objetivo es fricción con consecuencia, no una prisión.
- Publicación en Google Play: las políticas de Accessibility API y ubicación en segundo plano no admiten este uso.

**Consecuencias:**
- Positivas: latencia baja, sin consentimientos repetidos, un solo punto de detección (sin bloqueos dobles), menor consumo.
- Negativas: el usuario puede desactivar el servicio (mitigado con detección y penalización); algunos fabricantes lo desactivan al matar el proceso; no se capturan ventanas `FLAG_SECURE`; requiere Android 11+.
