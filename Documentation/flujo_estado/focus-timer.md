# Focus Timer — Estados de Tarea y de Sesión

> Objetivo: que una tarea `FOCUS_TIMER` no pase a `VERIFICADA` sin tiempo real acumulado (RN-02). Los estados de la **tarea** y de la **sesión** son independientes.

## 1. Estados de la tarea (`tareas_diarias.estado`)
```
PENDIENTE ──iniciar Focus──► EN_PROGRESO ──sesión COMPLETADA──► VERIFICADA
    │                            │ sesión CANCELADA/ABANDONADA
    │                            └──────────────► PENDIENTE
    ├──validación UBICACION / CONFIRMACION / FOTO ok ─────────► VERIFICADA
    ├──fallo de sensor (RN-06) ──► PENDIENTE_VALIDACION_TECNICA ──alternativa/reintento ok──► VERIFICADA
    ├──posponer (RN-08: máx. 1/día, no requerida_para_ocio) ──► POSPUESTA
    └──hora_limite superada (evaluado al leer) ──► VENCIDA ──completar──► VERIFICADA (es_tardia = 1)
```

## 2. Estados de la sesión (`sesiones_foco.estado`)
```
ACTIVA ──app fuera de lista blanca──► PAUSADA_POR_APP ──vuelve a app permitida/pantalla apagada──► ACTIVA
  │       (rigor REINICIAR: el intervalo se cierra con valido = 0 y el acumulado vuelve a 0)
  │
  ├──segundos_validos ≥ minutos_requeridos × 60──► LISTA_PARA_CIERRE ──cerrar con nota──► COMPLETADA
  ├──usuario cancela──► CANCELADA
  └──proceso muerto y no se retoma en 30 min──► ABANDONADA
```

## 3. Cálculo del tiempo
- Cada tramo continuo es una fila en `intervalos_foco` (inicio/fin en reloj de pared y monotónico + `boot_count`).
- `segundos_validos = Σ (fin_elapsed − inicio_elapsed)` de intervalos válidos del mismo `boot_count`; si hubo reinicio, se usa el reloj de pared del intervalo interrumpido hasta el último latido persistido (conservador).
- El servicio en primer plano solo muestra la notificación; si muere, el tiempo no se pierde porque se calcula desde la base.
- Conteo con pantalla apagada: cuenta como válido (límite documentado en RN-02).
