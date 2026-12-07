# Gatekeeper — Fase del Día (derivada)

> La fase **no se persiste**: se calcula con una función pura a partir de los hechos del día lógico (ADR-007). Las decisiones de acceso por app siguen `precedencia-reglas.md`.

```
                   ┌─────────────────────────────────────────────┐
 inicio del        │ ¿Hubo check-in a tiempo para hoy?           │
 día lógico ──────►│   no y lista sin registrar ─► CHECKIN_PENDIENTE_ESTRICTO
 (hora_despertar)  │   sí, o lista registrada después ─┐         │
                   └───────────────────────────────────┼─────────┘
                                                       ▼
                                            RUTINA_PENDIENTE
                                 (algún paso activo sin COMPLETADO;
                                  PENDIENTE_VALIDACION_TECNICA no frena
                                  esta fase, solo el ocio)
                                                       │ todos los pasos ok
                                                       ▼
                                                  PRODUCTIVA
                                 (tareas, Focus Timer, obligaciones,
                                  retos de práctica en tránsito)
                                                       │ reglas 3–10 sin incumplir
                                                       ▼
                                               OCIO_DISPONIBLE
```

- `OCIO_DISPONIBLE` significa que las condiciones del día se cumplen; el acceso a cada app aún pasa por concesión o reto (filas 11–12 de la precedencia).
- El reto de inglés **no es una fase**: es una interacción por intento de acceso que produce una `concesion_ocio` (RN-10).
- Si después aparece un bloqueo (obligación vencida, cambio de perfil, Strike 3), la fase calculada vuelve a `PRODUCTIVA` sin borrar nada de lo verificado.
- Al cambiar de día lógico se cierra `resumen_jornada` del día anterior.
