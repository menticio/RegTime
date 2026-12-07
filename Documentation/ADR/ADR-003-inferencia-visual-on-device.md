# ADR-003: Inferencia Visual 100 % On-Device y Descarte Inmediato de Imágenes
**Estado:** Aceptado (revisado tras la auditoría pre-implementación)

**Contexto:** El sistema necesita (a) validar condiciones físicas mediante foto (luz suficiente al tomar evidencia de la rutina) y (b) detectar desnudez o contenido sexual en pantalla para aplicar el sistema de 3 strikes. Enviar imágenes a un servidor aumentaría latencia, consumo de datos y exposición de privacidad.

**Decisión:**
- Toda evaluación visual se ejecuta en el dispositivo y el frame se descarta inmediatamente tras obtener el resultado; solo se persiste el evento estructurado.
- **Captura de pantalla:** mediante `AccessibilityService.takeScreenshot()` (API 30+), no `MediaProjection` (ver ADR-006).
- **Modelo:** clasificador de desnudez ligero (≤ 10 MB) ejecutado con LiteRT (TFLite), delegado GPU/NNAPI con respaldo en CPU. Licencia y precisión a validar en el spike de la Fase 0. Umbral configurable.
- **Alcance MVP:** solo desnudez/contenido sexual. Otras categorías ("morboso", violencia) requieren un ADR propio.
- **Foto de rutina/tareas:** foto en vivo con CameraX + chequeo de luminancia (histograma). La clasificación semántica (ej. "cama tendida") queda fuera del MVP.
- **Presupuesto de rendimiento:** escaneo solo en apps de riesgo visual, con pantalla encendida, frames con cambios (hash perceptual de una miniatura), entrada reducida a la resolución del modelo, y menor frecuencia ante estado térmico moderado o batería < 15 %.
- **Garantía de descarte:** el bitmap vive solo en el alcance de la inferencia, se libera en `finally` y nunca se escribe en `filesDir`/`cacheDir` ni en logs.

**Alternativas consideradas:**
- Análisis en servidor (Cloud Vision / APIs): latencia, dependencia de red, transmisión de capturas privadas.
- Guardar imágenes: ocupa espacio y crea un riesgo de privacidad sin valor analítico.
- `MediaProjection`: requiere consentimiento por sesión en Android 14+ y se pierde al morir el proceso.

**Consecuencias:**
- Positivas: baja latencia, privacidad, operación offline.
- Negativas: precisión limitada por el modelo y el hardware; no se pueden escanear ventanas `FLAG_SECURE` (ej. incógnito); posibles falsos positivos (se reportan, no se revierten).
