ADR-005: Motor de Reglas Centralizado con Prioridad de Estados y Tolerancia a Fallos Técnicos
Estado: Aceptado

Contexto: El sistema evalúa múltiples variables simultáneas: perfil horario híbrido, check-in nocturno, rutina matutina, Focus Timer, Geofencing/Wi-Fi, obligaciones laborales y strikes (con enfriamiento de 20–40 minutos). Si cada pantalla o servicio evalúa reglas por separado, pueden aparecer contradicciones o falsos bloqueos por falta de luz o señal.

Decisión: Centralizar la evaluación de acceso y estado en un Motor de Reglas / Gatekeeper único en la capa de dominio, con un orden explícito de precedencia y una regla de tolerancia a fallos técnicos (un fallo de sensor, baja iluminación o falta de señal no equivale a trampa automática ni bloquea indefinidamente sin alternativa).

Alternativas consideradas:

Validaciones dispersas en cada vista o módulo: Alto riesgo de inconsistencias entre pantallas, temporizadores y bloqueos.

Bloqueo rígido ante cualquier error de lectura: Generaría frustración en entornos reales (madrugada con poca luz, transporte o pérdida momentánea de GPS).

Consecuencias:

Positivas: Comportamiento predecible, reglas anti-trampa firmes y mayor resiliencia ante condiciones reales del entorno.

Negativas: Requiere diseñar con cuidado el orden de prioridad entre reglas y los caminos alternativos (pendiente / reintento).