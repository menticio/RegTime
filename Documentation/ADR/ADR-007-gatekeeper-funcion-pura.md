# ADR-007: Gatekeeper como Función Pura sobre un Snapshot del Día
**Estado:** Aceptado

**Contexto:** Los diagramas iniciales modelaban el día como una máquina de estados persistida (`RUTINA_MATUTINA_PENDIENTE → FASE_PRODUCTIVA_ACTIVA → RETO_INGLES_DESBLOQUEO → OCIO_HABILITADO`). Persistir esos estados implica que cada evento debe disparar la transición correcta; si el proceso muere, se pierde un evento o el usuario cambia de perfil, el estado guardado queda desincronizado de los hechos reales. Además, `RETO_INGLES_DESBLOQUEO` no es un estado del día sino una interacción por intento de acceso.

**Decisión:**
- Se persisten **hechos**: pasos de rutina completados, tareas y su estado, intervalos de foco, strikes y enfriamientos, concesiones, contexto actual, check-in realizado.
- `DaySnapshotRepository` construye un `DaySnapshot` inmutable (incluye la hora actual monotónica y de pared vía un `Clock` inyectable).
- `GatekeeperEngine.evaluar(snapshot, paquete) → Decision` es una función pura, sin acceso a Android ni a la base de datos, que aplica la tabla de `flujo_estado/precedencia-reglas.md`.
- La **fase del día** (`CHECKIN_PENDIENTE_ESTRICTO`, `RUTINA_PENDIENTE`, `PRODUCTIVA`, `OCIO_DISPONIBLE`) se deriva con otra función pura y nunca se almacena.
- El reto de inglés produce una **concesión** persistida (hecho), no un estado.

**Alternativas consideradas:**
- Máquina de estados persistida: frágil ante eventos perdidos y difícil de probar.
- Reglas evaluadas en cada servicio: ver ADR-005.

**Consecuencias:**
- Positivas: tests unitarios en JVM por tabla de casos, sin emulador; recuperación trivial tras la muerte del proceso; cambios de perfil o de hora se reflejan de inmediato.
- Negativas: el snapshot se construye en cada evaluación (mitigado con consultas indexadas por `fecha_logica` y caché invalidada al escribir).
