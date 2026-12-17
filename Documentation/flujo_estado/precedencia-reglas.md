# Precedencia de Reglas del Gatekeeper (tabla canónica)

> Única fuente de verdad del orden de evaluación. `GatekeeperEngine` (ADR-007) la implementa tal cual y `GatekeeperEngineTest` tiene al menos un caso por fila. Cualquier otro documento la referencia, no la copia.

Se evalúa de arriba hacia abajo; **la primera regla que aplica decide la acción**, pero la decisión incluye **todos** los motivos incumplidos de las filas 1–10 para mostrarlos en la pantalla de bloqueo.

| # | Regla (`ReasonCode`) | Aplica a | Resultado |
|---|---|---|---|
| 0 | `LISTA_DURA` — paquete del sistema, propio, launcher, teclado, marcador, SMS, ajustes | todo | PERMITIR |
| 1 | `ENFRIAMIENTO` — enfriamiento o bloqueo extendido por strikes vigente | `ENTRETENIMIENTO` + app infractora | BLOQUEAR (hasta) |
| 2 | `FOCUS` — sesión de foco activa o pausada por app (no `LISTA_PARA_CIERRE`: con el tiempo cumplido ya no restringe) y app fuera de la lista blanca | todo excepto `TRABAJO` y lista dura | PAUSAR_FOCUS + BLOQUEAR |
| 3 | `HORARIO_DESCANSO` — franja `DESCANSO` (hora límite noche → hora despertar) | `ENTRETENIMIENTO` | BLOQUEAR |
| 4 | `CHECKIN_PENDIENTE` — modo estricto: no hubo check-in a tiempo y aún no se registró la lista | `ENTRETENIMIENTO` | BLOQUEAR |
| 5 | `RUTINA_PENDIENTE` — rutina matutina incompleta (RN-09 aplicado) | `ENTRETENIMIENTO` | BLOQUEAR |
| 6 | `OBLIGACION_VENCIDA` — tarea `es_critica` en estado `VENCIDA` | `ENTRETENIMIENTO` | BLOQUEAR |
| 7 | `FUERA_DE_VENTANA` — fuera de la ventana de ocio del perfil (en modo estricto, también antes de `TARDE_NOCHE`) | `ENTRETENIMIENTO` | BLOQUEAR |
| 8 | `CONTEXTO_LABORAL` — contexto `EMPRESA` | `ENTRETENIMIENTO` | BLOQUEAR |
| 9 | `TAREAS_PENDIENTES` — tareas `requerida_para_ocio` sin `VERIFICADA` (RN-09 aplicado) | `ENTRETENIMIENTO` | BLOQUEAR (lista) |
| 10 | `CHECKIN_REQUERIDO` — pasada `hora_limite_noche − 45 min` sin check-in de esta noche (RN-12) | `ENTRETENIMIENTO` | BLOQUEAR |
| 11 | `CONCESION_VIGENTE` — concesión no revocada con `hasta` futuro | `ENTRETENIMIENTO` | PERMITIR |
| 12 | `RETO_REQUERIDO` — retos de inglés habilitados en el perfil | `ENTRETENIMIENTO` | PEDIR_RETO |
| 13 | `SIN_RESTRICCION` | resto | PERMITIR (y, para `ENTRETENIMIENTO`, crear concesión `DIRECTA`) |

## Notas
- Las apps `NEUTRA` y `APRENDIZAJE` solo se ven afectadas por las filas 0, 1 (si son la app infractora) y 2.
- Si aparece una regla 1–10 mientras hay una concesión vigente, la concesión se **revoca** (`revocada_en`). Ejemplo: Strike 3 durante el ocio.
- "Regla de retorno" del diagrama anterior: no hace falta. Como el estado se deriva, cualquier cambio (tarea vencida, cambio de perfil) se refleja en la siguiente evaluación sin perder lo verificado.
