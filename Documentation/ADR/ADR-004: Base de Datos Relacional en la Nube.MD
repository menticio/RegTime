ADR-004: Base de Datos Relacional en la Nube (Supabase / Neon — PostgreSQL) para Analítica
Estado: Aceptado

Contexto: Tras operar localmente durante el día, se requiere consolidar el historial de jornadas, cumplimiento de rutinas, minutos de Focus Timer, retos de inglés y eventos de control para analizar el impacto del tiempo a mediano y largo plazo sin incurrir en costos en la etapa personal.

Decisión: Utilizar una base de datos PostgreSQL gestionada en capa gratuita (Supabase o Neon) para almacenar los registros sincronizados por lotes desde SQLite y ejecutar consultas estadísticas e históricas.

Alternativas consideradas:

Almacenamiento de objetos (ej. Backblaze B2) como base principal: Adecuado para archivos o respaldos pesados, pero no para consultas relacionales ni analítica directa sobre métricas estructuradas.

Solo almacenamiento local sin copia remota: Expone el historial a pérdida si el dispositivo se daña, se pierde o se restablece.

Consecuencias:

Positivas: Modelo relacional claro, consultas analíticas sencillas y respaldo estructurado sin costo dentro de los límites gratuitos.

Negativas: Requiere un proceso de sincronización por lotes (batch sync) y respetar las cuotas del plan gratuito.