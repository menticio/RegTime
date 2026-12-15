# Protección Visual y Ciclos de Strikes

```
[MONITOREO_ACTIVO]  (pantalla encendida + app es_riesgo_visual; captura ≤ 1,5 s; frames sin cambio se saltan)
        │ puntuación ≥ umbral
        ▼
[EXPULSAR (HOME ≤ 1 s) + REGISTRAR STRIKE en el ciclo actual]
        │
        ├── ciclo 1, strike 1 ──► [ADVERTENCIA 1/3] ──► MONITOREO_ACTIVO
        ├── ciclo 1, strike 2 ──► [ADVERTENCIA 2/3] ──► MONITOREO_ACTIVO
        ├── ciclo 1, strike 3 ──► [ENFRIAMIENTO 20–40 min]
        │                         alcance: toda la categoría ENTRETENIMIENTO + app infractora
        │                         concesiones vigentes se revocan
        │                             │ vence bloqueado_hasta (monotónico y pared)
        │                             ▼
        │                         MONITOREO_ACTIVO, comienza ciclo 2 (umbral = 1)
        └── ciclo ≥ 2, strike 1 ──► [BLOQUEO_EXTENDIDO_DIA] hasta el fin del día lógico
```

- **Reinicio:** ciclos y contadores vuelven a cero al cambiar de día lógico.
- **Persistencia:** solo el evento (`fecha_logica`, `ciclo`, `numero_strike`, `package_name`, `puntuacion_modelo`, `bloqueado_hasta`, `bloqueado_hasta_elapsed`, `boot_count`). El frame se libera en `finally` y nunca toca disco ni logs.
- **Reloj:** el enfriamiento termina solo cuando se cumplen **ambos** plazos (monotónico, si es el mismo arranque, y de pared); cambiar la hora del sistema no lo acorta.
- **Falso positivo:** se puede reportar desde la advertencia; queda marcado para ajustar el umbral, pero el strike no se revierte.
- **Captura fallida** (`FLAG_SECURE`, error del sistema): se ignora sin strike y se cuenta como métrica.
- **Presupuesto térmico:** si el estado térmico es ≥ moderado o la batería < 15 %, el intervalo de captura sube a 3 s y se registra.

## Notas de implementación (Fase 6)

- Una detección con un enfriamiento vigente (posible en una app de riesgo visual que no es de ocio) se trata como reincidencia: bloqueo hasta el fin del día.
- El número de strike se limita a 3 (CHECK del DDL): en el ciclo 2 los strikes siguientes suben hasta 3 y ahí se quedan.
- El escaneo empieza solo si el Gatekeeper permitió la app; una app bloqueada no se escanea.
- Detalles del modelo, el umbral y las métricas: `Documentation/06-estructura-y-contrato-rn-kotlin.md`, Fase 6.
