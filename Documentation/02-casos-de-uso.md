Catálogo Maestro de Casos de Uso
CU-01: Configurar Perfil Horario Híbrido y Zonas de Contexto
Módulo: Configuración y Motor Híbrido

Actor: Usuario

Precondiciones: La aplicación tiene concedidos los permisos básicos del sistema (estadísticas de uso, superposición de pantalla, ubicación y cámara).

Disparador: El usuario accede a la configuración inicial o edita su rutina (ej. cambio de horario laboral o fin de semana).

Flujo Principal:

El usuario crea o selecciona un perfil horario (ej. Jornada Laboral L-V, Fin de Semana, Horario Flexible).

Define su hora de despertar (ej. 4:00 a. m.), hora límite de planificación nocturna (ej. 11:00 p. m.) y ventanas de entretenimiento permitidas.

Clasifica las aplicaciones instaladas en categorías: Esenciales/Trabajo, Aprendizaje/Neutras y Entretenimiento/Bloqueables.

Registra sus puntos geográficos clave mediante coordenadas y radio (Zona Casa, Zona Empresa/Prácticas) y redes Wi-Fi asociadas.

El sistema guarda el perfil y activa las reglas correspondientes al día y contexto actual.

Flujos Alternativos:

FA-01 (Cambio de día o turno): El usuario activa manualmente un perfil distinto (ej. festivo o trabajo remoto) y el sistema recalcula inmediatamente las ventanas de bloqueo.

Postcondiciones: El motor de reglas opera bajo el perfil horario y geográfico configurado.

CU-02: Registrar Prioridades del Día Siguiente (Check-in Nocturno)
Módulo: Planificación Nocturna

Actor: Usuario / Sistema

Precondiciones: Existe un perfil activo con una hora límite nocturna configurada (máximo 11:00 p. m.).

Disparador: Alerta programada antes de la hora límite nocturna (ej. 10:15 p. m.) o apertura manual de la lista de planificación.

Flujo Principal:

El sistema bloquea temporalmente las apps de entretenimiento y despliega el formulario de compromiso para el día siguiente.

El usuario registra entre 3 y 5 tareas prioritarias, asignando a cada una su categoría (Empresa/Prácticas, Proyecto Personal, Hábito/Hogar).

Para cada tarea, el usuario define el método de validación anti-trampa (Focus Timer, Foto/Luz natural, Ubicación GPS/Wi-Fi o Confirmación con evidencia).

El sistema valida que exista al menos una tarea prioritaria registrada y bloquea la lista para el inicio del día siguiente.

Flujos Alternativos:

FA-01 (No completada antes de las 11:00 p. m.): Si llega la hora de dormir sin registrar la lista, el sistema inicia la jornada siguiente en Modo Estricto, impidiendo cualquier desbloqueo matutino hasta completar la planificación del día.

Postcondiciones: Queda generada la lista de condiciones obligatorias para el día siguiente.

CU-03: Ejecutar Rutina Matutina Base
Módulo: Rutina Matutina y Gatekeeper

Actor: Usuario / Sistema

Precondiciones: Inicio de la jornada según el perfil activo (ej. 4:00 a. m.) y bloqueo preventivo de aplicaciones de entretenimiento activo.

Disparador: Primer desbloqueo del dispositivo en la mañana.

Flujo Principal:

El sistema mantiene bloqueadas todas las aplicaciones de entretenimiento y muestra la secuencia de hábitos biológicos matutinos (tomar agua, estiramiento, bañarse, organizar espacio/cama).

El usuario ejecuta cada hábito en orden y solicita su validación.

El sistema verifica cada paso según su regla (temporizador corto de estiramiento, captura visual con luz suficiente para cama/espacio, confirmación de secuencia).

Al completar todos los hábitos base, el sistema cambia el estado del día a Fase Productiva Habilitada.

Flujos Alternativos:

FA-01 (Baja luminosidad al tomar foto): Si no hay suficiente luz natural o artificial para validar la foto (ej. 4:15 a. m.), el sistema solicita encender linterna/luz o pospone la captura visual hasta que exista luz natural, manteniendo el seguimiento pendiente sin bloquear el avance laboral.

Postcondiciones: La rutina matutina queda registrada como cumplida y se habilita la gestión de tareas del día.

CU-04: Validar Cumplimiento de Tarea mediante Focus Timer Vinculado
Módulo: Validación Anti-Trampa y Productividad

Actor: Usuario / Sistema

Precondiciones: Existe una tarea pendiente con regla de validación por tiempo mínimo de concentración.

Disparador: El usuario inicia una sesión de trabajo/estudio sobre una tarea específica.

Flujo Principal:

El sistema inicia un temporizador con la duración exigida (ej. 25 o 45 minutos) y monitorea la aplicación en primer plano.

El usuario trabaja en la tarea (con pantalla apagada o usando únicamente las apps permitidas para esa actividad).

Al cumplirse el tiempo mínimo requerido, el sistema habilita el botón de finalización y solicita una nota breve de cierre.

El sistema marca la tarea como Verificada.

Flujos Alternativos:

FA-01 (Apertura de app no permitida): Si el usuario abre una app de entretenimiento o fuera de la lista blanca durante la sesión, el sistema interrumpe el acceso, pausa (o reinicia, según nivel de rigor) el temporizador y muestra una alerta de enfoque.

Postcondiciones: La tarea queda validada con tiempo real de concentración invertido.

CU-05: Validar Cumplimiento y Contexto por Ubicación (Geofencing / Wi-Fi)
Módulo: Motor Contextual y Ubicación

Actor: Sistema / Usuario

Precondiciones: Zonas geográficas (Zona Casa, Zona Empresa) y redes Wi-Fi configuradas en CU-01.

Disparador: Evento de entrada (ENTER) o salida (EXIT) de una geocerca, o cambio de red Wi-Fi.

Flujo Principal:

El sistema detecta la transición de ubicación del usuario (ej. salida de Zona Casa hacia Modo Tránsito, o entrada a Zona Empresa).

Actualiza automáticamente el contexto activo del usuario y ajusta las reglas de bloqueo permitidas para ese entorno.

Cuando el usuario intenta marcar como completada una tarea vinculada a ubicación (ej. asistencia puntual o actividad presencial en empresa), el sistema comprueba que ubicacion_actual coincida con la zona exigida.

Al cumplirse la condición geográfica, autoriza el cierre de la tarea.

Flujos Alternativos:

FA-01 (Intento de validación fuera de zona): Si el usuario intenta marcar la tarea desde una ubicación distinta a la configurada, el sistema rechaza la validación e indica que debe encontrarse en la zona requerida.

Postcondiciones: El estado contextual se mantiene sincronizado con la ubicación real del usuario y las tareas georreferenciadas quedan verificadas.

CU-06: Supervisar Obligaciones de Empresa / Prácticas en Uso Neutro
Módulo: Guardián de Obligaciones Laborales

Actor: Sistema / Usuario

Precondiciones: Existen tareas marcadas en categoría Empresa / Prácticas con estado Pendiente o En progreso.

Disparador: El usuario interactúa con el teléfono en aplicaciones neutras o no bloqueadas (mensajería, navegador, utilidades) durante una ventana activa.

Flujo Principal:

El sistema detecta actividad en pantalla fuera de las apps de entretenimiento y verifica si hay obligaciones laborales pendientes.

Respetando el intervalo anti-fatiga configurado, despliega un aviso contextual: "Tienes pendiente [Tarea de Empresa]. ¿Ya la completaste?".

El usuario selecciona Sí, ya quedó y completa la validación correspondiente (nota de avance o timer).

El sistema actualiza el estado de la obligación laboral y detiene los recordatorios sobre esa tarea.

Flujos Alternativos:

FA-01 (Tarea aún en progreso): El usuario selecciona Aún no. El sistema ofrece iniciar un Focus Timer (CU-04) o reprograma el siguiente recordatorio tras un intervalo definido.

FA-02 (Tarea crítica vencida): Si una tarea laboral supera su hora límite sin completarse, el sistema bloquea el acceso a cualquier app de entretenimiento hasta su resolución.

Postcondiciones: Las responsabilidades laborales mantienen prioridad visible incluso durante el uso cotidiano del teléfono.

CU-07: Desbloquear Aplicaciones de Entretenimiento
Módulo: Gatekeeper y Control de Acceso

Actor: Usuario / Sistema

Precondiciones: Rutina matutina completada (CU-03), tareas prioritarias del día verificadas (CU-04 / CU-05), sin obligaciones laborales críticas atrasadas (CU-06) y horario dentro de la ventana permitida (CU-01).

Disparador: El usuario intenta abrir una aplicación clasificada como Entretenimiento.

Flujo Principal:

El sistema intercepta la apertura de la aplicación y evalúa todas las condiciones previas (rutina, tareas, ubicación y horario).

Al comprobar que todas las condiciones están en TRUE, el sistema redirige al reto de inglés (CU-08) si está habilitado, o concede el acceso directo.

Habilita el uso de la aplicación dentro del tiempo o ventana horaria permitida.

Flujos Alternativos:

FA-01 (Condiciones incompletas): Si falta alguna tarea o rutina, el sistema bloquea la apertura y muestra una pantalla resumen con los requisitos pendientes y un acceso directo para completarlos.

Postcondiciones: El acceso al entretenimiento ocurre únicamente como recompensa tras cumplir las prioridades del día.

CU-08: Resolver Reto Interactivo de Inglés para Acceso
Módulo: Micro-Aprendizaje de Inglés

Actor: Usuario / Sistema

Precondiciones: El usuario cumple las condiciones base de desbloqueo (CU-07) o se encuentra en Modo Tránsito con retos habilitados.

Disparador: Solicitud de apertura de una aplicación de entretenimiento o inicio de bloque de práctica.

Flujo Principal:

El sistema selecciona una palabra, expresión o frase acorde al nivel y contexto del usuario (tecnología, trabajo, uso diario).

Presenta el reto interactivo (pronunciación por voz mediante reconocimiento de habla, escritura activa o completar frase en contexto).

El usuario responde al reto y el sistema evalúa la precisión de la respuesta.

Al superar el reto, el sistema registra el progreso en el banco de vocabulario y libera el acceso a la aplicación solicitada.

Flujos Alternativos:

FA-01 (Entorno ruidoso o sin micrófono): El usuario cambia la modalidad de Voz a Escritura o Selección contextual para completar el reto sin depender del audio.

FA-02 (Respuesta incorrecta): El sistema muestra la pronunciación/escritura correcta, ofrece una pista y presenta un segundo intento antes de conceder el paso.

Postcondiciones: Se refuerza el vocabulario activo en inglés antes de cada sesión de ocio y se actualiza el historial de aprendizaje.

CU-09: Detectar Contenido Explícito en Pantalla y Aplicar Sistema de Strikes
Módulo: Protección Visual y Bienestar Mental

Actor: Sistema (Servicio en segundo plano)

Precondiciones: Servicio de análisis visual activo y permisos de captura de pantalla concedidos.

Disparador: Uso activo de cualquier aplicación en el dispositivo (navegadores, redes sociales, mensajería, etc.).

Flujo Principal:

El servicio en segundo plano muestrea periódicamente fotogramas de la pantalla y los procesa mediante un modelo local de detección de contenido explícito/morboso (desnudez, zonas íntimas o contenido sexual).

Al detectar contenido que supera el umbral de probabilidad configurado, el sistema fuerza inmediatamente la salida de la aplicación (regreso a pantalla de inicio o pantalla de bloqueo).

Incrementa el contador diario de advertencias (strikes = strikes + 1) y muestra una alerta de advertencia (Strike 1/3 o Strike 2/3) recordando el propósito de bienestar mental.

Al alcanzar el Strike 3, el sistema bloquea completamente la aplicación infractora durante un periodo de enfriamiento configurado (entre 20 y 40 minutos).

Flujos Alternativos:

FA-01 (Reincidencia tras enfriamiento): Si tras cumplirse los 20–40 minutos el usuario vuelve a incurrir en una detección en la misma jornada, el sistema aplica un bloqueo extendido por el resto del bloque horario.

Postcondiciones: Se interrumpe la exposición a contenido explícito en tiempo real, se registra el evento en las métricas de control y se aplica la sanción temporal correspondiente.

CU-10: Consultar Métricas de Conciencia e Impacto del Tiempo
Módulo: Analítica y Seguimiento Personal

Actor: Usuario

Precondiciones: Existen registros históricos de jornadas, tareas verificadas, sesiones de foco o advertencias.

Disparador: El usuario abre la sección de estadísticas o revisión semanal de la aplicación.

Flujo Principal:

El sistema consolida los datos de cumplimiento de rutina matutina, porcentaje de tareas prioritarias verificadas, horas reales de Focus Timer, palabras de inglés dominadas y días libres de advertencias visuales.

Presenta indicadores claros comparando el tiempo invertido en alto impacto vs. tiempo en entretenimiento.

El usuario identifica patrones de dispersión o franjas horarias de mayor rendimiento para ajustar su perfil híbrido (CU-01).

Flujos Alternativos:

FA-01 (Sin datos suficientes): Si es el primer día de uso, el sistema muestra una vista guía explicando qué indicadores se medirán al cerrar la jornada.

Postcondiciones: El usuario obtiene retroalimentación objetiva sobre la calidad e impacto de su tiempo.