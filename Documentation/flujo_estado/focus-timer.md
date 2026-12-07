Evita que una tarea marcada con FOCUS_TIMER pase a completada sin tiempo real acumulado.

PENDIENTE: Creada en el check-in nocturno o asignada como obligación. Aún no inicia sesión.

EN_PROGRESO: El Focus Timer está corriendo. Si la tarea exige lista blanca de apps y se abre una app prohibida, el temporizador pasa a PAUSADA_POR_APP (o se reinicia si configuraste modo estricto).

PAUSADA_POR_APP: Muestra aviso de foco y bloquea la distracción. Al volver a una app permitida (o apagar pantalla si está habilitado el conteo offline), regresa a EN_PROGRESO.

LISTA_PARA_CIERRE: segundos_validos >= minutos_requeridos * 60. Habilita el botón de cierre y la nota breve.

VERIFICADA: Cumplió la condición exigida (FOCUS_TIMER, UBICACION, FOTO_LUZ o CONFIRMACION). Cuenta para liberar el desbloqueo.

PENDIENTE_VALIDACION_TECNICA: Aplica cuando hubo falla de sensor o baja luz (RN-06): no marca como hecha por trampa, pero tampoco bloquea eternamente el resto del día si tiene alternativa o reintento.