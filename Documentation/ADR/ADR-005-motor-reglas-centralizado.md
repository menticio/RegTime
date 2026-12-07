# ADR-005: Motor de Reglas Centralizado con Prioridad de Estados y Tolerancia a Fallos Técnicos
**Estado:** Aceptado (revisado tras la auditoría pre-implementación)

**Contexto:** El sistema evalúa simultáneamente perfil horario, check-in, rutina, Focus Timer, contexto, obligaciones laborales, strikes y concesiones. Si cada pantalla o servicio evalúa reglas por separado aparecen contradicciones, bloqueos dobles o falsos bloqueos por falta de luz o señal.

**Decisión:**
- Un único `GatekeeperEngine` en la capa de dominio, implementado como función pura (ADR-007).
- Una **única tabla de precedencia** en `flujo_estado/precedencia-reglas.md`. Cualquier otro documento la referencia, no la copia.
- La decisión devuelve **todos** los motivos incumplidos para mostrarlos al usuario.
- **Tolerancia a fallos técnicos (RN-06):** un fallo de sensor, baja iluminación o falta de señal produce `PENDIENTE_VALIDACION_TECNICA` con alternativa concreta, nunca una trampa automática ni un bloqueo indefinido.
- **Cupo anti-abuso (RN-09):** solo una validación técnica pendiente por día lógico cuenta para el desbloqueo, y solo tras completar su alternativa.

**Alternativas consideradas:**
- Validaciones dispersas por vista o servicio: inconsistencias y bloqueos duplicados.
- Bloqueo rígido ante cualquier error de lectura: frustración en condiciones reales.
- Tolerancia sin cupo: puerta trasera (tapar la cámara = desbloqueo).

**Consecuencias:**
- Positivas: comportamiento predecible y testeable, reglas anti-trampa firmes, resiliencia ante el entorno.
- Negativas: requiere mantener la tabla de precedencia y su batería de tests sincronizadas.
