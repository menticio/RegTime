# ADR-004: Supabase (PostgreSQL) para Analítica y Respaldo
**Estado:** Aceptado (revisado tras la auditoría pre-implementación)

**Contexto:** Tras operar localmente, se requiere consolidar el historial de jornadas, rutinas, Focus Timer, retos y eventos de control para análisis a mediano y largo plazo, sin costo en la etapa personal y sin exponer credenciales de servicio en el APK.

**Decisión:**
- Usar **Supabase** (PostgreSQL gestionado, capa gratuita). Se descarta Neon para el MVP porque Supabase ofrece de forma integrada Auth, API REST (PostgREST) y Row Level Security, lo que permite que el móvil escriba de forma segura sin un backend propio.
- Autenticación de un único usuario (Supabase Auth). Todas las tablas tienen `user_id` y políticas RLS `user_id = auth.uid()`. La clave `service_role` nunca se incluye en la app.
- Escritura por lotes con `upsert` idempotente por UUID. La nube es copia, no fuente de verdad (ADR-002).
- Esquema remoto versionado con migraciones SQL en el repositorio (`supabase/migrations/`).
- No se sincronizan frames ni coordenadas exactas de las zonas.

**Alternativas consideradas:**
- Neon (PostgreSQL serverless): válido, pero requeriría un backend o capa de API propia para no exponer credenciales.
- Almacenamiento de objetos (ej. Backblaze B2): no apto para consultas relacionales.
- Solo almacenamiento local: riesgo de pérdida del historial.

**Consecuencias:**
- Positivas: modelo relacional, consultas analíticas sencillas, seguridad por RLS sin backend.
- Negativas: cuotas del plan gratuito y pausa de proyectos inactivos (mitigado por el sync diario); requiere mantener dos esquemas (Room y Postgres) alineados.
