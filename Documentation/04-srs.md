# SRS — Especificación de Requisitos de Software

### **1. Propósito y Alcance del SRS**
Este documento especifica los comportamientos, restricciones y condiciones técnicas que debe cumplir la aplicación personal de **gestión consciente del tiempo, control de hábitos y protección visual**. El sistema busca evitar la dispersión temprana, condicionar el entretenimiento a la ejecución verificada de prioridades (rutina matutina, tareas críticas y obligaciones laborales), reforzar el inglés en micro-retos y proteger la salud mental mediante detección visual de contenido explícito con sistema de 3 *strikes* y enfriamiento de 20 a 40 minutos.

**Plataforma objetivo:** Android 11 (API 30) o superior (`minSdk = 30`, requerido por `AccessibilityService.takeScreenshot()`, ver ADR-006). Distribución personal por instalación directa del APK (sideload).

### **1.1 Glosario**
| Término | Definición |
|---|---|
| **Día lógico** (`fecha_logica`) | Jornada que inicia en la `hora_despertar` del perfil efectivo y termina justo antes de la siguiente `hora_despertar`. Todo lo ocurrido entre la hora límite nocturna y la hora de despertar pertenece al día lógico anterior. Ver RN-07. |
| **Perfil efectivo** | Perfil horario que gobierna un día lógico: el override manual del día si existe; si no, el perfil cuyo `dias_semana` incluye ese día. |
| **Franja horaria** | Segmento del día lógico derivado del perfil: `MANANA`, `JORNADA`, `TARDE_NOCHE`, `DESCANSO`. |
| **Contexto** | Ubicación lógica del usuario: `CASA`, `EMPRESA`, `TRANSITO`, `DESCONOCIDO`. Es ortogonal a la franja horaria. |
| **Concesión de ocio** | Permiso temporal (duración configurable) para usar apps de entretenimiento, generado al superar el reto de inglés o al cumplir condiciones sin reto. |
| **Ciclo de strikes** | Secuencia de detecciones dentro de un día lógico que termina en un enfriamiento. |
| **Lista dura** | Paquetes que nunca se bloquean (marcador, SMS, contactos, emergencias, launcher, System UI, teclados, ajustes, la propia app). |

2. Requisitos Funcionales (RF)

| **ID** | **Requisito Funcional** | **Trazabilidad** | **Descripción Detallada** |
| --- | --- | --- | --- |
| **RF-01** | **Gestión de Perfiles Horarios Híbridos** | CU-01 | Permitir crear, editar y activar perfiles por días de la semana (`dias_semana`) o contexto (ej. *Laboral L-V*, *Fin de semana*, *Flexible*), definiendo hora de despertar (ej. 4:00 a. m.), hora límite nocturna (máx. 11:00 p. m.), ventanas horarias de entretenimiento, número mínimo/máximo de tareas nocturnas, rigor del Focus Timer (`PAUSAR`/`REINICIAR`), intervalo anti-fatiga de recordatorios y duración de la concesión de ocio. Permitir un override manual del perfil que caduca al terminar el día lógico. |
| **RF-02** | **Clasificación de Aplicaciones** | CU-01, CU-07 | Permitir clasificar las aplicaciones instaladas como `ENTRETENIMIENTO`, `NEUTRA`, `TRABAJO` o `APRENDIZAJE`, y marcar cuáles son de riesgo visual (navegadores, redes sociales, galería). Los paquetes de la lista dura no son clasificables ni bloqueables. |
| **RF-03** | **Configuración de Geocercas y Redes Wi-Fi** | CU-01, CU-05 | Permitir registrar zonas (`CASA`, `EMPRESA`) con latitud, longitud y radio, y asociar una o varias redes Wi-Fi (SSID) por zona. El contexto `TRANSITO`/`DESCONOCIDO` se deriva; no se configura como zona. |
| **RF-04** | **Check-in Nocturno de Prioridades** | CU-02 | Solicitar antes de la hora límite nocturna el registro de entre `min_tareas` y `max_tareas` (por defecto 3–5) tareas para el día lógico siguiente, asignando categoría, método de verificación y si es requerida para el ocio (mínimo una). Usa el perfil efectivo del día siguiente. |
| **RF-05** | **Activación de Modo Estricto por Omisión Nocturna** | CU-02, CU-07 | Si el check-in no se completa antes de la hora límite nocturna, el día lógico siguiente inicia en modo estricto: (a) se bloquea el entretenimiento hasta registrar la lista; (b) no hay ventana de ocio antes de `TARDE_NOCHE`; (c) el Focus Timer opera en rigor `REINICIAR`; (d) se registra en el resumen de la jornada. |
| **RF-06** | **Secuencia de Rutina Matutina** | CU-03 | Bloquear las aplicaciones de entretenimiento desde el inicio del día lógico hasta completar los pasos de rutina definidos por el usuario (plantilla `pasos_rutina`: ej. agua, estiramiento, baño, organizar espacio). |
| **RF-07** | **Verificación Visual con Luz / Condición** | CU-03, CU-04 | Permitir validar tareas o pasos físicos mediante una foto tomada en vivo (no desde galería) evaluada localmente por luminancia. La clasificación semántica (ej. "cama tendida") queda fuera del MVP. Los casos de baja luminosidad aplican RN-06/RN-09. |
| **RF-08** | **Focus Timer Vinculado a Tarea y App** | CU-04 | Proveer un temporizador ligado a una tarea y a su lista blanca de apps (persistida en la tarea); pausar o reiniciar el acumulado (según rigor) si se abre una app no permitida, y habilitar el cierre solo al cumplir el tiempo mínimo. El tiempo se calcula a partir de intervalos persistidos medidos con reloj monotónico. |
| **RF-09** | **Validación por Ubicación / Contexto** | CU-05 | Evaluar la red Wi-Fi o la ubicación actual al intentar completar tareas georreferenciadas, rechazando el cierre si el usuario está fuera de la zona requerida y rechazando ubicaciones simuladas (*mock*). |
| **RF-10** | **Recordatorio de Obligaciones de Empresa en Uso Neutro** | CU-06 | Detectar actividad en apps no bloqueadas cuando existan tareas `EMPRESA` pendientes y mostrar recordatorios respetando el intervalo anti-fatiga, con opciones de confirmar avance, abrir Focus Timer o posponer. |
| **RF-11** | **Gatekeeper Condicionado de Entretenimiento** | CU-07 | Interceptar la apertura de apps y decidir el acceso exclusivamente mediante el motor de reglas central y su tabla de precedencia única (`flujo_estado/precedencia-reglas.md`). |
| **RF-12** | **Retos Interactivos de Inglés para Acceso** | CU-08 | Presentar retos cortos de inglés (selección, escritura o voz) al solicitar acceso a entretenimiento o en modo tránsito. La respuesta la evalúa la capa nativa. Superar el reto genera una concesión de ocio con duración configurable. |
| **RF-13** | **Detección de Contenido Explícito y Sistema de 3 Strikes** | CU-09 | Analizar capturas de pantalla en tiempo real mediante modelo local en apps de riesgo visual; ante detección de desnudez o contenido sexual, expulsar de la app, emitir advertencia (Strike 1/3, 2/3) y, al Strike 3, bloquear toda la categoría `ENTRETENIMIENTO` y la app infractora durante **20 a 40 minutos**. |
| **RF-14** | **Panel de Conciencia e Impacto del Tiempo** | CU-10 | Calcular y mostrar, desde la base local, métricas históricas de cumplimiento matutino, tareas verificadas, minutos reales en Focus Timer, retos de inglés, strikes, días limpios y eventos de manipulación. |
| **RF-15** | **Registro de Obligaciones Ad-Hoc** | CU-11 | Permitir añadir tareas durante el día (ej. asignación del jefe) con hora límite y criticidad. Nunca permite eliminar tareas del día. |
| **RF-16** | **Onboarding de Permisos y Protección Degradada** | CU-12 | Solicitar permisos de forma progresiva por módulo, detectar en todo momento si un permiso crítico fue revocado o el servicio fue detenido, y notificar al usuario el estado de protección degradada. |

3. Requisitos No Funcionales (RNF)

| **ID** | **Requisito No Funcional** | **Categoría** | **Especificación Técnica Esperada** |
| --- | --- | --- | --- |
| **RNF-01** | **Eficiencia Energética en Rutinas de Larga Duración** | Rendimiento / Batería | El sistema debe operar durante jornadas extensas (4:00 a. m. a 11:00 p. m., incluyendo ~2 h de traslado) sin agotar la batería, priorizando eventos del SO (accesibilidad, conectividad Wi-Fi, geocercas) sobre *polling*. El escaneo visual se limita a apps de riesgo, pantalla encendida y frames con cambios, y reduce su frecuencia ante estado térmico moderado o batería < 15 %. |
| **RNF-02** | **Latencia de Intercepción y Expulsión** | Rendimiento | La intercepción de apps bloqueadas (RF-11) debe mostrar la pantalla de bloqueo en **< 1 s** desde el cambio de app. En apps de riesgo, el intervalo de muestreo visual debe ser **≤ 1,5 s** y la expulsión **≤ 1 s** tras la detección. |
| **RNF-03** | **Procesamiento Local en Dispositivo (On-Device)** | Privacidad / Arquitectura | La evaluación de imágenes (RF-07) y el escaneo visual (RF-13) deben ejecutarse localmente; ningún fotograma se escribe a disco, se registra en logs ni se transmite. |
| **RNF-04** | **Resiliencia ante Caída de Señal o Transporte** | Disponibilidad / Conectividad | Todas las funciones centrales (bloqueo, Focus Timer, retos de inglés, detección visual, check-in nocturno y métricas) deben funcionar **100% offline**. La nube solo recibe copias. |
| **RNF-05** | **Persistencia y Supervivencia en Segundo Plano** | Fiabilidad | Ningún estado crítico (sesión de foco, enfriamiento, concesión) vive solo en memoria: se persiste en SQLite y se reconstruye tras la muerte del proceso o un reinicio. Geocercas y alarmas se re-registran tras el arranque. Un chequeo periódico verifica que el servicio de accesibilidad siga activo. |
| **RNF-06** | **Usabilidad y Baja Fricción de Registro** | Usabilidad | Las interacciones diarias (check-in nocturno, responder aviso de tarea laboral o completar reto de inglés) deben resolverse en pocos toques o segundos. |
| **RNF-07** | **Tolerancia a Condiciones Ambientales (Luz / Ruido)** | Robustez | El sistema debe contemplar poca luz en madrugada y ruido en transporte, ofreciendo modos alternativos (ej. reto de voz → escritura → selección) sin dejar al usuario atrapado en un bucle de error. |
| **RNF-08** | **Trazabilidad y Auditoría de Estado** | Mantenibilidad / Auditoría | Cada cambio de estado de tarea, sesión de Focus Timer, transición de contexto, strike, concesión y evento de manipulación debe registrarse en `eventos_auditoria` con timestamp, día lógico y motivo. |
| **RNF-09** | **Integridad Temporal (Anti-manipulación del reloj)** | Seguridad | Duraciones (Focus, enfriamiento, concesión) se miden con reloj monotónico (`elapsedRealtime`) además del reloj de pared. Los cambios de hora/zona horaria del sistema se registran como evento de auditoría y nunca acortan un enfriamiento. |
| **RNF-10** | **Sincronización Idempotente** | Fiabilidad / Datos | La sincronización hacia la nube es unidireccional (dispositivo → nube), por lotes, idempotente (upsert por UUID) y sin pérdida de actualizaciones concurrentes (control por `version`/`synced_version`). |

### **4. Reglas de Negocio (RN)**
- **RN-01 (No hay desbloqueo gratuito por tiempo solo):** La llegada de una hora específica no desbloquea por sí sola las apps de entretenimiento si faltan las condiciones obligatorias del día (rutina matutina y tareas `requerida_para_ocio` verificadas).

- **RN-02 (Anti-trampa por tiempo real):** Una tarea configurada con Focus Timer no puede pasar a estado *Verificada* manualmente si el tiempo acumulado válido es menor al umbral definido. Límite conocido: el conteo con pantalla apagada valida ausencia de distracción en el teléfono, no la ejecución del trabajo.

- **RN-03 (Contexto geográfico obligatorio):** Las tareas o reglas atadas a ubicación/red solo se validan cuando el contexto coincide con la zona configurada. Un SSID desconocido o ilegible nunca se interpreta como `EMPRESA` ni `CASA`.

- **RN-04 (Progresión de 3 strikes y ventana de enfriamiento):** En el primer ciclo del día lógico, el primer y segundo *strike* generan expulsión y advertencia; el tercero activa un bloqueo de **20 a 40 minutos** (configurable) sobre toda la categoría `ENTRETENIMIENTO` y la app infractora. Tras el enfriamiento comienza un nuevo ciclo con umbral 1: la siguiente detección aplica bloqueo extendido hasta el fin del día lógico. Todo se reinicia al cambiar de día lógico. Un falso positivo puede reportarse, pero no revierte el strike.

- **RN-05 (Prioridad de obligaciones laborales):** Las tareas `EMPRESA` tienen prioridad en recordatorios durante el uso del teléfono; si son críticas (`es_critica`) y superan su `hora_limite`, bloquean el ocio.

- **RN-06 (Fallo técnico != trampa automática):** Si un sensor o condición ambiental impide la validación directa, el sistema registra `PENDIENTE_VALIDACION_TECNICA` con una alternativa concreta en lugar de marcar como completada sin mérito o bloquear permanentemente. Sujeto al cupo de RN-09.

- **RN-07 (Día lógico):** `fecha_logica = fecha(hora_local − hora_despertar del perfil efectivo)`. Strikes, check-in, tareas, concesiones y resumen se agrupan por día lógico. Los timestamps se almacenan en epoch ms UTC junto con la zona horaria del dispositivo.

- **RN-08 (Sellado de la lista nocturna):** Tras la hora límite nocturna, la lista del día siguiente queda sellada: se pueden **añadir** tareas y **posponer** como máximo una tarea por día (con motivo, nunca una `requerida_para_ocio`), pero no eliminar tareas ni reducir `minutos_requeridos`.

- **RN-09 (Cupo de validación técnica):** Solo una tarea o paso en `PENDIENTE_VALIDACION_TECNICA` por día lógico cuenta como cumplido para el desbloqueo, y únicamente tras completar su alternativa (ej. Focus Timer de 5 min o confirmación + reintento posterior). Cada uso queda auditado.

- **RN-10 (Concesión de ocio con duración):** Superar un reto de inglés genera una concesión válida por `duracion_concesion_min` o hasta el fin de la ventana de ocio (lo que ocurra primero). Mientras esté vigente no se piden nuevos retos. Una regla de mayor prioridad (ej. enfriamiento) la anula.

- **RN-11 (Manipulación con consecuencia):** Desactivar el servicio de accesibilidad, revocar permisos críticos, forzar la detención o cambiar la hora del sistema se registra como evento `MANIPULACION`; el día lógico siguiente inicia en modo estricto. El sistema no intenta impedir la desinstalación.

- **RN-12 (Check-in requerido para ocio nocturno):** A partir de `hora_limite_noche − 45 min`, el ocio requiere haber completado el check-in de esa noche.
