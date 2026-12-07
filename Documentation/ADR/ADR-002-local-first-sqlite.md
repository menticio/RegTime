# ADR-002: Enfoque Local-First con SQLite como Fuente de Verdad Primaria
**Estado:** Aceptado (revisado tras la auditoría pre-implementación)

**Contexto:** La rutina diaria incluye trayectos con intermitencia de datos móviles, jornadas extensas y reglas estrictas (Focus Timer, check-in nocturno, 3 strikes). Depender de una red para evaluar un bloqueo o registrar un minuto de foco generaría fallos o demoras.

**Decisión:**
- SQLite en el dispositivo, gestionado con **Room** desde Kotlin, es la base transaccional principal (modo WAL, claves foráneas activas, migraciones versionadas con esquema exportado).
- **Kotlin es el único escritor y lector directo**; React Native accede solo a través del módulo nativo.
- La sincronización es **unidireccional (dispositivo → nube)**. La nube nunca modifica el estado local. Una restauración en un dispositivo nuevo será un proceso manual explícito en una fase posterior.
- Cada tabla sincronizable lleva `version` (se incrementa en cada escritura), `synced_version` y `deleted_at` (borrado lógico). Identificadores UUIDv7 generados en el dispositivo.
- Timestamps como `INTEGER` epoch ms UTC + zona horaria del dispositivo; agrupación por `fecha_logica` (RN-07).

**Alternativas consideradas:**
- Dependencia directa de API/nube: latencia, fallos sin señal, riesgo de perder estados en tránsito.
- Memoria o preferencias simples: insuficiente para historial, transacciones y auditoría.
- Bandera booleana `synced`: descartada; pierde actualizaciones si la fila cambia durante el envío.
- Acceso a SQLite desde RN y Kotlin a la vez: descartado; dos escritores generan condiciones de carrera y duplican la lógica de validación.

**Consecuencias:**
- Positivas: respuesta inmediata, operación 100 % offline, recuperación tras cierres inesperados, sin conflictos de sincronización.
- Negativas: exige mantener migraciones de Room y un worker de sincronización con versionado.
