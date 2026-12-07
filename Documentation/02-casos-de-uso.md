# Catálogo Maestro de Casos de Uso

> Las reglas de negocio (RN-xx) y el glosario (día lógico, concesión, ciclo de strikes, lista dura) están en `04-srs.md`. El orden de evaluación de reglas está en `flujo_estado/precedencia-reglas.md`.

## CU-01: Configurar Perfil Horario Híbrido y Zonas de Contexto
**Módulo:** Configuración y Motor Híbrido · **Actor:** Usuario

**Precondiciones:** Onboarding básico completado (CU-12). Los permisos adicionales (ubicación, cámara, micrófono) se solicitan al activar el módulo que los necesita, no aquí.

**Disparador:** El usuario accede a la configuración inicial o edita su rutina.

**Flujo Principal:**
1. El usuario crea o selecciona un perfil horario (ej. Jornada Laboral L-V, Fin de Semana, Horario Flexible) y marca los días de la semana en que aplica.
2. Define hora de despertar (ej. 4:00 a. m.), hora límite nocturna (máx. 11:00 p. m.), ventanas de entretenimiento, número mínimo/máximo de tareas nocturnas, rigor del Focus Timer (`PAUSAR`/`REINICIAR`), intervalo anti-fatiga, duración de concesión de ocio y enfriamiento del Strike 3 (20–40 min).
3. Clasifica las aplicaciones instaladas en `ENTRETENIMIENTO`, `NEUTRA`, `TRABAJO` o `APRENDIZAJE` y marca las de riesgo visual. La lista dura no aparece como clasificable.
4. Registra sus zonas (`CASA`, `EMPRESA`) con coordenadas, radio y una o varias redes Wi-Fi.
5. Define los pasos de su rutina matutina (orden, nombre, método de validación).
6. El sistema valida que no haya dos perfiles cubriendo el mismo día de la semana, guarda y reevalúa el estado actual.

**Flujos Alternativos:**
- **FA-01 (Cambio de día o turno):** El usuario fuerza un perfil distinto para hoy (festivo, trabajo remoto). Se registra un override que caduca al terminar el día lógico; el sistema reevalúa inmediatamente.
- **FA-02 (Día sin perfil):** Si ningún perfil cubre el día, se usa el perfil marcado como predeterminado.

**Postcondiciones:** El motor de reglas opera bajo el perfil efectivo y las zonas configuradas.

## CU-02: Registrar Prioridades del Día Siguiente (Check-in Nocturno)
**Módulo:** Planificación Nocturna · **Actor:** Usuario / Sistema

**Precondiciones:** Existe un perfil efectivo para el día lógico siguiente.

**Disparador:** Notificación programada antes de la hora límite nocturna (ej. 10:15 p. m.) o apertura manual.

**Flujo Principal:**
1. El sistema despliega el formulario de compromiso para el día lógico siguiente usando el perfil efectivo de ese día. (El check-in no bloquea apps por sí mismo; desde `hora_limite_noche − 45 min` el ocio requiere haberlo hecho — RN-12.)
2. El usuario registra entre `min_tareas` y `max_tareas` (por defecto 3–5) tareas, asignando categoría (`EMPRESA`, `PROYECTO`, `HABITO`), método de validación (`FOCUS_TIMER`, `FOTO`, `UBICACION`, `CONFIRMACION`), y marcando al menos una como requerida para el ocio. Las tareas `EMPRESA` pueden llevar hora límite y criticidad.
3. La capa nativa valida cantidad y coherencia (ej. `FOCUS_TIMER` exige minutos > 0; `UBICACION` exige zona).
4. Al llegar la hora límite nocturna la lista queda sellada (RN-08).

**Flujos Alternativos:**
- **FA-01 (No completada antes de la hora límite):** El día lógico siguiente inicia en modo estricto (RF-05): entretenimiento bloqueado hasta registrar la lista, sin ventana de ocio antes de `TARDE_NOCHE` y Focus Timer en rigor `REINICIAR`.
- **FA-02 (Edición posterior):** Antes de la hora límite la lista es editable libremente; después solo se puede añadir o posponer según RN-08.

**Postcondiciones:** Queda generada la lista de condiciones obligatorias del día lógico siguiente.

## CU-03: Ejecutar Rutina Matutina Base
**Módulo:** Rutina Matutina y Gatekeeper · **Actor:** Usuario / Sistema

**Precondiciones:** Inicio del día lógico según el perfil efectivo.

**Disparador:** El usuario abre la app (o la pantalla de bloqueo lo dirige a la rutina). No se requiere detectar el "primer desbloqueo": la regla `RUTINA_PENDIENTE` rige desde el inicio del día lógico.

**Flujo Principal:**
1. El sistema muestra los pasos de rutina del perfil (ej. agua, estiramiento, baño, organizar espacio).
2. El usuario ejecuta cada paso y solicita su validación.
3. El sistema verifica cada paso según su método (temporizador corto, foto en vivo con luminancia suficiente, confirmación).
4. Al completar todos los pasos, la fase del día pasa a `PRODUCTIVA`.

**Flujos Alternativos:**
- **FA-01 (Baja luminosidad al tomar foto):** El sistema solicita encender una luz; si persiste, el paso queda `PENDIENTE_VALIDACION_TECNICA` con reintento a partir de una hora configurable (ej. 06:30). No bloquea la fase productiva, pero cuenta como requisito para el ocio hasta completarse o aplicar RN-09.

**Postcondiciones:** La rutina queda registrada en `registro_rutina` y se habilita la gestión de tareas del día.

## CU-04: Validar Cumplimiento de Tarea mediante Focus Timer Vinculado
**Módulo:** Validación Anti-Trampa y Productividad · **Actor:** Usuario / Sistema

**Precondiciones:** Existe una tarea con `tipo_validacion = FOCUS_TIMER`, `minutos_requeridos > 0` y (opcional) lista blanca de apps.

**Disparador:** El usuario inicia una sesión sobre una tarea específica.

**Flujo Principal:**
1. El sistema crea una sesión `ACTIVA`, abre un intervalo persistido y muestra una notificación con el cronómetro.
2. El usuario trabaja (pantalla apagada o usando solo apps de la lista blanca, la lista dura o `TRABAJO`).
3. Cuando `segundos_validos ≥ minutos_requeridos × 60`, la sesión pasa a `LISTA_PARA_CIERRE` y se habilita el cierre con nota breve.
4. Al cerrar, la sesión pasa a `COMPLETADA` y la tarea a `VERIFICADA`.

**Flujos Alternativos:**
- **FA-01 (Apertura de app no permitida):** Se bloquea la app; la sesión pasa a `PAUSADA_POR_APP` (rigor `PAUSAR`) o el acumulado se reinicia (rigor `REINICIAR`). Al volver a una app permitida, regresa a `ACTIVA`.
- **FA-02 (Muerte del proceso):** Al reiniciarse, el sistema reconstruye la sesión desde los intervalos persistidos. Si pasan más de 30 min sin poder retomarla, pasa a `ABANDONADA`.
- **FA-03 (Cancelación):** El usuario cancela; la sesión pasa a `CANCELADA` y la tarea vuelve a `PENDIENTE` (el tiempo acumulado se conserva en el historial pero no se suma a otra sesión).

**Postcondiciones:** La tarea queda validada con tiempo real de concentración invertido.

## CU-05: Validar Cumplimiento y Contexto por Ubicación (Wi-Fi / Geofencing)
**Módulo:** Motor Contextual y Ubicación · **Actor:** Sistema / Usuario

**Precondiciones:** Zonas y redes Wi-Fi configuradas (CU-01); permiso de ubicación (incluida en segundo plano) concedido.

**Disparador:** Conexión/desconexión de una red Wi-Fi registrada (señal primaria) o evento de geocerca ENTER/EXIT (señal secundaria).

**Flujo Principal:**
1. El sistema detecta la transición y deriva el contexto: `CASA`, `EMPRESA`, `TRANSITO` (salió de una zona conocida durante `MANANA`/`JORNADA`/regreso y aún no entra a otra) o `DESCONOCIDO`.
2. Registra la transición en auditoría y reevalúa las reglas.
3. Al intentar completar una tarea `UBICACION`, obtiene una ubicación actual (timeout 15 s) o usa el SSID conectado, y compara con la zona requerida.
4. Si coincide, la tarea pasa a `VERIFICADA`.

**Flujos Alternativos:**
- **FA-01 (Fuera de zona):** Se rechaza la validación indicando la zona requerida.
- **FA-02 (Sin señal / timeout):** Aplica RN-06: `PENDIENTE_VALIDACION_TECNICA` con reintento.
- **FA-03 (Ubicación simulada):** Se rechaza y se registra evento `MANIPULACION`.

**Postcondiciones:** El contexto refleja la ubicación real y las tareas georreferenciadas quedan verificadas.

## CU-06: Supervisar Obligaciones de Empresa / Prácticas en Uso Neutro
**Módulo:** Guardián de Obligaciones Laborales · **Actor:** Sistema / Usuario

**Precondiciones:** Existen tareas `EMPRESA` en estado `PENDIENTE` o `EN_PROGRESO`.

**Disparador:** El usuario usa apps no bloqueadas (`NEUTRA`, `APRENDIZAJE`) durante `JORNADA` o `TARDE_NOCHE`.

**Flujo Principal:**
1. El sistema verifica que haya obligaciones pendientes y que haya pasado el intervalo anti-fatiga desde el último recordatorio de esa tarea.
2. Muestra el aviso: "Tienes pendiente [Tarea]. ¿Ya la completaste?".
3. El usuario selecciona *Sí, ya quedó* y completa la validación correspondiente a su método.
4. El sistema actualiza la tarea y detiene los recordatorios sobre ella.

**Flujos Alternativos:**
- **FA-01 (Aún no):** Ofrece iniciar Focus Timer (CU-04) o reprograma tras el intervalo anti-fatiga.
- **FA-02 (Tarea crítica vencida):** Si una tarea con `es_critica = 1` supera su `hora_limite`, pasa a `VENCIDA` y bloquea el entretenimiento hasta resolverla (se puede verificar tarde; queda marcada como tardía).

**Postcondiciones:** Las responsabilidades laborales mantienen prioridad visible. Cada recordatorio y respuesta queda en `recordatorios_obligacion`.

## CU-07: Desbloquear Aplicaciones de Entretenimiento
**Módulo:** Gatekeeper y Control de Acceso · **Actor:** Usuario / Sistema

**Precondiciones:** Ninguna; el caso se ejecuta en cada intento de apertura.

**Disparador:** El usuario abre una app clasificada como `ENTRETENIMIENTO`.

**Flujo Principal:**
1. El servicio de accesibilidad detecta la app en primer plano.
2. El motor de reglas evalúa el snapshot del día según `flujo_estado/precedencia-reglas.md`.
3. Si hay una concesión vigente, permite el acceso sin reto.
4. Si todas las condiciones se cumplen y no hay concesión, redirige al reto de inglés (CU-08) si está habilitado, o crea una concesión directa.

**Flujos Alternativos:**
- **FA-01 (Condiciones incompletas):** Muestra la pantalla nativa de bloqueo con **todos** los motivos incumplidos y un acceso directo para resolver cada uno.

**Postcondiciones:** El acceso al entretenimiento ocurre solo como recompensa y queda registrado como concesión.

## CU-08: Resolver Reto Interactivo de Inglés para Acceso
**Módulo:** Micro-Aprendizaje de Inglés · **Actor:** Usuario / Sistema

**Precondiciones:** El Gatekeeper devolvió `PEDIR_RETO` (CU-07), o el usuario está en contexto `TRANSITO` con práctica habilitada (en ese caso el reto no genera concesión).

**Disparador:** Intento de apertura de entretenimiento o inicio de bloque de práctica.

**Flujo Principal:**
1. La capa nativa selecciona un término según repetición espaciada y nivel del usuario, y devuelve el reto sin la respuesta.
2. La UI presenta el reto en la modalidad preferida (`SELECCION`, `ESCRITURA` o `VOZ`).
3. El usuario responde; la capa nativa evalúa la respuesta (normalizada; tolerancia de 1 carácter en escritura; transcripción en voz).
4. Si acierta, se registra el intento y se crea una concesión de ocio (RN-10).

**Flujos Alternativos:**
- **FA-01 (Ruido o sin micrófono / sin reconocimiento offline):** Cambia a `ESCRITURA` o `SELECCION`. La modalidad `VOZ` se oculta si no hay reconocimiento de voz offline disponible.
- **FA-02 (Respuesta incorrecta):** Muestra pista y permite un segundo intento. Si falla de nuevo, muestra la respuesta correcta y presenta un **reto nuevo en `SELECCION`**. Nunca se concede acceso sin acertar ni se entra en un bucle sin salida.

**Postcondiciones:** Se actualiza el progreso del término y el historial (`intentos_reto`).

## CU-09: Detectar Contenido Explícito en Pantalla y Aplicar Sistema de Strikes
**Módulo:** Protección Visual y Bienestar Mental · **Actor:** Sistema (servicio de accesibilidad)

**Precondiciones:** Servicio de accesibilidad activo con capacidad de captura (`canTakeScreenshot`).

**Disparador:** Pantalla encendida con una app marcada como de riesgo visual en primer plano.

**Flujo Principal:**
1. El servicio captura la pantalla cada ≤ 1,5 s, descarta frames sin cambios y procesa los demás con el modelo local de desnudez/contenido sexual.
2. Si la puntuación supera el umbral configurado, descarta el frame, fuerza la salida (HOME) en ≤ 1 s y registra el strike.
3. Muestra advertencia (Strike 1/3 o 2/3).
4. Al Strike 3, bloquea toda la categoría `ENTRETENIMIENTO` y la app infractora durante el enfriamiento configurado (20–40 min).

**Flujos Alternativos:**
- **FA-01 (Reincidencia tras enfriamiento):** En el siguiente ciclo del mismo día lógico, la primera detección aplica bloqueo extendido hasta el fin del día lógico.
- **FA-02 (Falso positivo):** El usuario puede reportarlo desde la advertencia; se marca para ajustar el umbral, pero el strike no se revierte.
- **FA-03 (Ventana protegida / captura fallida):** Si la captura falla (ej. `FLAG_SECURE`), se ignora sin strike y se registra la métrica.

**Postcondiciones:** Se interrumpe la exposición, solo se persiste el evento estructurado (nunca la imagen) y se aplica la sanción.

## CU-10: Consultar Métricas de Conciencia e Impacto del Tiempo
**Módulo:** Analítica y Seguimiento Personal · **Actor:** Usuario

**Precondiciones:** Existen registros en la base local.

**Disparador:** El usuario abre estadísticas o la revisión semanal.

**Flujo Principal:**
1. El sistema consulta la base local (no la nube): `resumen_jornada`, sesiones de foco, intentos de reto, strikes, eventos de auditoría y tiempo en entretenimiento (estadísticas de uso del SO).
2. Presenta indicadores de alto impacto vs. entretenimiento, días limpios y manipulaciones.
3. El usuario identifica patrones para ajustar su perfil (CU-01).

**Flujos Alternativos:**
- **FA-01 (Sin datos suficientes):** Muestra una vista guía con los indicadores que se medirán al cerrar el primer día lógico.

**Postcondiciones:** El usuario obtiene retroalimentación objetiva sobre su tiempo.

## CU-11: Registrar Obligación Ad-Hoc
**Módulo:** Planificación / Guardián de Obligaciones · **Actor:** Usuario

**Precondiciones:** Día lógico en curso.

**Disparador:** El usuario recibe una nueva obligación durante el día (ej. asignación del jefe).

**Flujo Principal:**
1. El usuario crea la tarea con categoría, método de validación, hora límite opcional y criticidad.
2. La tarea se registra con `origen = AD_HOC` en el día lógico actual.
3. Si es `EMPRESA`, entra en el ciclo de recordatorios (CU-06).

**Flujos Alternativos:**
- **FA-01 (Intento de eliminar tareas):** No está permitido eliminar tareas del día (RN-08); solo posponer según cupo.

**Postcondiciones:** La obligación forma parte de las condiciones del día.

## CU-12: Onboarding de Permisos y Recuperación de Protección Degradada
**Módulo:** Plataforma / Permisos · **Actor:** Usuario / Sistema

**Precondiciones:** Primera ejecución, activación de un módulo nuevo, o permiso crítico revocado.

**Disparador:** Inicio de la app o evento de permiso revocado / servicio detenido.

**Flujo Principal:**
1. El sistema muestra el estado de cada permiso requerido por los módulos activos.
2. Guía paso a paso: permitir "ajustes restringidos" (APK instalado fuera de Play Store, Android 13+), activar el servicio de accesibilidad, notificaciones, exclusión de optimización de batería e inicio automático según fabricante.
3. Al conceder cada permiso, el estado se actualiza.

**Flujos Alternativos:**
- **FA-01 (Protección degradada):** Un chequeo periódico detecta el servicio desactivado o un permiso revocado; notifica con alta prioridad, registra un evento `MANIPULACION` (RN-11) y muestra la guía de recuperación.

**Postcondiciones:** Los módulos activos tienen los permisos que necesitan, o el usuario sabe exactamente qué falta.
