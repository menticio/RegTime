### **1. Propósito y Alcance del SRS**
Este documento especifica los comportamientos, restricciones y condiciones técnicas que debe cumplir la aplicación personal de **gestión consciente del tiempo, control de hábitos y protección visual**. El sistema busca evitar la dispersión temprana, condicionar el entretenimiento a la ejecución verificada de prioridades (rutina matutina, tareas críticas y obligaciones laborales), reforzar el inglés en micro-retos y proteger la salud mental mediante detección visual de contenido explícito con sistema de 3 *strikes* y enfriamiento de 20 a 40 minutos.

2. Requisitos Funcionales (RF)

| **ID** | **Requisito Funcional** | **Trazabilidad** | **Descripción Detallada** |
| --- | --- | --- | --- |
| **RF-01** | **Gestión de Perfiles Horarios Híbridos** | CU-01 | Permitir crear, editar y activar perfiles por tipo de día o contexto (ej. *Laboral L-V*, *Fin de semana*, *Flexible*), definiendo hora de despertar (ej. 4:00 a. m.), hora límite nocturna (máx. 11:00 p. m.) y ventanas horarias de entretenimiento. |
| **RF-02** | **Clasificación de Aplicaciones** | CU-01, CU-07 | Permitir clasificar las aplicaciones instaladas en el dispositivo como *Entretenimiento/Bloqueables*, *Aprendizaje/Neutras* o *Esenciales/Trabajo*, y administrar excepciones según el perfil activo. |
| **RF-03** | **Configuración de Geocercas y Redes Wi-Fi** | CU-01, CU-05 | Permitir registrar zonas geográficas con latitud, longitud y radio (ej. *Casa*, *Empresa/Prácticas*) y asociar redes Wi-Fi (SSID) para determinar el contexto del usuario (ZONA_CASA, ZONA_EMPRESA, MODO_TRANSITO). |
| **RF-04** | **Check-in Nocturno de Prioridades** | CU-02 | Solicitar antes de la hora límite nocturna (máx. 11:00 p. m.) el registro de 3 a 5 tareas prioritarias para el día siguiente, asignando categoría y método de verificación a cada una. |
| **RF-05** | **Activación de Modo Estricto por Omisión Nocturna** | CU-02, CU-07 | Si el usuario no completa la lista de prioridades antes de la hora límite nocturna configurada, activar automáticamente un modo estricto al día siguiente que impida desbloquear apps de entretenimiento hasta registrar y cumplir las tareas. |
| **RF-06** | **Secuencia de Rutina Matutina** | CU-03 | Bloquear las aplicaciones de entretenimiento desde el inicio de la jornada hasta completar los hábitos base definidos (tomar agua, estiramiento, bañarse, arreglar espacio). |
| **RF-07** | **Verificación Visual con Luz Natural / Condición** | CU-03, CU-04 | Permitir validar tareas físicas (ej. cama tendida) mediante captura directa evaluada localmente para comprobar el cumplimiento de la condición, manejando casos de baja luminosidad sin bloquear indebidamente el avance del día. |
| **RF-08** | **Focus Timer Vinculado a Tarea y App** | CU-04 | Proveer un temporizador ligado a una tarea y a una lista de apps permitidas; pausar o reiniciar el contador (según configuración) si se abre una app no permitida, y habilitar el cierre de la tarea solo al cumplir el tiempo mínimo. |
| **RF-09** | **Validación por Ubicación / Contexto** | CU-05 | Evaluar la ubicación o red Wi-Fi activa al intentar completar tareas georreferenciadas o desbloquear bloques contextuales, rechazando el cierre si el usuario está fuera de la zona requerida. |
| **RF-10** | **Recordatorio de Obligaciones de Empresa en Uso Neutro** | CU-06 | Detectar actividad en apps neutras (fuera de entretenimiento) cuando existan tareas de *Empresa/Prácticas* pendientes y mostrar recordatorios periódicos con opciones de confirmar avance, abrir Focus Timer o posponer. |
| **RF-11** | **Gatekeeper Condicionado de Entretenimiento** | CU-07 | Interceptar el intento de apertura de apps de entretenimiento y permitir el acceso únicamente si se cumplen rutina matutina, tareas prioritarias verificadas, condiciones de obligaciones laborales y ventana horaria del perfil. |
| **RF-12** | **Retos Interactivos de Inglés para Acceso** | CU-08 | Presentar retos cortos de inglés (voz/pronunciación, escritura activa o completar frase en contexto) al solicitar acceso a entretenimiento o en modo tránsito, permitiendo alternar modalidad si hay ruido o falta de micrófono. |
| **RF-13** | **Detección de Contenido Explícito y Sistema de 3 Strikes** | CU-09 | Analizar fotogramas de la pantalla en tiempo real mediante modelo local; ante detección de contenido explícito/morboso (desnudez o contenido sexual), expulsar de la app, emitir advertencia (Strike 1/3, Strike 2/3) y, al Strike 3, bloquear la app durante **20 a 40 minutos**. |
| **RF-14** | **Panel de Conciencia e Impacto del Tiempo** | CU-10 | Calcular y mostrar métricas históricas de cumplimiento matutino, tareas verificadas, minutos reales en Focus Timer, palabras/retos de inglés completados y registro de *strikes* o días limpios. |
3. Requisitos No Funcionales (RNF)



| **ID** | **Requisito No Funcional** | **Categoría** | **Especificación Técnica Esperada** |
| --- | --- | --- | --- |
| **RNF-01** | **Eficiencia Energética en Rutinas de Larga Duración** | Rendimiento / Batería | El sistema debe operar durante jornadas extensas (despertar 4:00 a. m. hasta 11:00 p. m., incluyendo ~2 h de traslado) sin agotar la batería de forma prematura, priorizando *Geofencing* y eventos del SO sobre *polling* continuo de GPS. |
| **RNF-02** | **Latencia de Intercepción y Expulsión** | Rendimiento | La intercepción de apps bloqueadas (RF-11) y la expulsión ante detección de contenido explícito (RF-13) deben ejecutarse en menos de **1 a 2 segundos** tras el evento o detección. |
| **RNF-03** | **Procesamiento Local en Dispositivo (On-Device)** | Privacidad / Arquitectura | La evaluación de imágenes para tareas (RF-07) y el escaneo visual de contenido explícito (RF-13) deben ejecutarse localmente en el dispositivo, sin depender de subir capturas de pantalla a servidores externos. |
| **RNF-04** | **Resiliencia ante Caída de Señal o Transporte** | Disponibilidad / Conectividad | Todas las funciones centrales (bloqueo, Focus Timer, retos de inglés base, detección visual y check-in nocturno) deben funcionar **100% offline**, dado que los trayectos de transporte público pueden presentar intermitencia de datos móviles. |
| **RNF-05** | **Persistencia y Supervivencia en Segundo Plano** | Fiabilidad | Los servicios de monitoreo, temporizadores (Focus Timer) y contadores de *strikes* deben sobrevivir a cierres de interfaz o reinicios parciales del sistema mediante servicios persistentes y almacenamiento local transaccional. |
| **RNF-06** | **Usabilidad y Baja Fricción de Registro** | Usabilidad | Las interacciones diarias (check-in nocturno, responder aviso de tarea laboral o completar reto de inglés) deben resolverse en pocos toques o segundos, evitando flujos pesados que lleven a abandonar la app. |
| **RNF-07** | **Tolerancia a Condiciones Ambientales (Luz / Ruido)** | Robustez | El sistema debe contemplar escenarios de poca luz en madrugada y ruido ambiental en transporte, ofreciendo modos alternativos (ej. cambiar reto de inglés de voz a escritura) sin dejar al usuario atrapado en un bucle de error. |
| **RNF-08** | **Trazabilidad y Auditoría de Estado** | Mantenibilidad / Auditoría | Cada cambio de estado de tarea, sesión de Focus Timer, transición de zona y *strike* aplicado debe quedar registrado con marca de tiempo (timestamp) y motivo para facilitar la analítica (RF-14) y depuración. |
### **4. Reglas de Negocio (RN)**
- **RN-01 (No hay desbloqueo gratuito por tiempo solo):** La llegada de una hora específica no desbloquea por sí sola las apps de entretenimiento si faltan las condiciones obligatorias del día (rutina matutina y tareas prioritarias verificadas).

- **RN-02 (Anti-trampa por tiempo real):** Una tarea configurada con Focus Timer no puede pasar a estado *Verificada* manualmente si el tiempo acumulado válido es menor al umbral definido.

- **RN-03 (Contexto geográfico obligatorio):** Las tareas o reglas atadas a ubicación/red solo se validan cuando el estado contextual coincide con la zona configurada.

- **RN-04 (Progresión de 3 strikes y ventana de enfriamiento):** El primer y segundo *strike* generan expulsión de la app y advertencia visible; el tercer *strike* activa un bloqueo temporal obligatorio de **20 a 40 minutos** (configurable dentro de ese rango).

- **RN-05 (Prioridad de obligaciones laborales):** Las tareas marcadas como *Empresa/Prácticas* tienen prioridad en recordatorios durante el uso del teléfono y pueden bloquear el ocio si están vencidas o críticas.

- **RN-06 (Fallo técnico != trampa automática):** Si un sensor o condición ambiental (como baja luz al inicio de la mañana o falta de señal) impide la validación directa, el sistema debe registrar *pendiente/alternativa* en lugar de marcar como completada sin mérito o bloquear permanentemente por error de hardware.


