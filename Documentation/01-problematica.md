Documento Base
Contexto
El usuario enfrenta una transición hacia una rutina de alta exigencia (jornada laboral/prácticas de 8:00 a. m. a 5:00 p. m., desplazamientos diarios de ~2 horas en transporte público y desarrollo de proyectos personales, con ventana de descanso entre 11:00 p. m. y 4:00 a. m.). En este escenario, el margen de tiempo libre y la energía cognitiva son recursos críticos.

Problema Central
El uso impulsivo de aplicaciones de entretenimiento y la exposición a estímulos visuales hiperestimulantes o explícitos deterioran la claridad mental desde primeras horas del día, provocan procrastinación en las prioridades diarias y reducen el rendimiento tanto laboral como personal. Los bloqueadores tradicionales fallan porque:

Solo restringen por tiempo fijo, sin validar si el usuario cumplió sus hábitos base o tareas clave.

Permiten desbloquear apps con un clic o marcar tareas falsamente completadas ("autoengaño").

No protegen en tiempo real contra contenido visual morboso/explícito dentro de apps permitidas (navegadores o redes sociales).

Son rígidos y no se adaptan a jornadas híbridas (días laborales vs. fines de semana o cambios de turno).

Objetivo del Sistema
Desarrollar una aplicación móvil de gestión consciente de la atención y bienestar digital que condicione el acceso al entretenimiento al cumplimiento verificado de rutinas matutinas y tareas prioritarias definidas la noche anterior, incorporando horarios flexibles (híbridos) y un módulo de detección preventiva de contenido explícito en pantalla.

2. Módulos Principales Identificados
Para que tu arquitectura quede limpia desde el día uno, tu sistema se divide naturalmente en 4 dominios o módulos:

Módulo de Planificación Nocturna y Compromiso (Check-in de Noche): Captura antes de las 11:00 p. m. de las tareas críticas del día siguiente.

Módulo de Rutina Matutina y Desbloqueo Progresivo (Gatekeeper): Bloqueo de apps de entretenimiento desde el despertar hasta completar hábitos biológicos/base (agua, estiramiento, baño) + validación de tareas prioritarias.

Módulo de Horarios Híbridos y Contexto: Perfiles adaptables (ej. Modo Prácticas L-V, Modo Fin de Semana, Modo Transporte para aprovechar la hora de TransMilenio en lectura/estudio offline o descanso).

Módulo de Protección Visual en Tiempo Real (Guardian / Escaneo): Monitoreo local en dispositivo para detectar contenido explícito/morboso en pantalla, emitir advertencias progresivas (sistema de 3 strikes) y aplicar enfriamiento temporal (20–40 min).