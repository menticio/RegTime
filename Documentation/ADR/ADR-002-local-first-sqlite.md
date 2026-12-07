ADR-002: Enfoque Local-First con SQLite como Fuente de Verdad Primaria
Estado: Aceptado

Contexto: La rutina diaria incluye trayectos de transporte público con posible intermitencia de datos móviles, jornadas extensas y reglas estrictas como el Focus Timer, el check-in antes de las 11:00 p. m. y el sistema de 3 strikes. Depender de una red o servidor para evaluar un bloqueo o registrar un minuto de foco generaría fallos o demoras.

Decisión: Adoptar una arquitectura Local-First, utilizando SQLite en el dispositivo como base de datos transaccional principal para el estado operativo del día, reglas, sesiones, vocabulario y eventos, marcando cada registro con estado de sincronización (synced).

Alternativas consideradas:

Dependencia directa de API/Nube: Introduciría latencia, fallos sin señal y riesgo de perder estados críticos en tránsito.

Solo almacenamiento en memoria o preferencias simples: Insuficiente para consultas históricas, integridad transaccional y auditoría de eventos.

Consecuencias:

Positivas: Respuesta inmediata, funcionamiento 100 % offline y resistencia ante cierres inesperados de la app.

Negativas: Exige diseñar sincronización incremental y manejo de estados locales frente a actualizaciones remotas.