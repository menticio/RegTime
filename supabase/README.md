# Respaldo en Supabase (Fase 5)

La nube es una **copia** de la base local (ADR-002, ADR-004): el teléfono sube, nunca descarga, y la app funciona igual sin conexión ni proyecto configurado.

## Puesta en marcha (una vez)

1. Crea un proyecto en [Supabase](https://supabase.com) (plan gratuito).
2. **Authentication → Providers → Email:** deja el acceso por correo y desactiva los registros públicos («Allow new users to sign up»). Es una app de un solo usuario.
3. **Authentication → Users → Add user:** crea tu usuario con correo y contraseña.
4. **SQL Editor:** ejecuta, en orden, los archivos de `supabase/migrations/` (o `supabase db push` con la CLI enlazada al proyecto).
5. **Project Settings → API:** copia la *Project URL* y la clave **anon** (nunca la `service_role`) en `android/local.properties` (no se versiona):

   ```properties
   supabase.url=https://<proyecto>.supabase.co
   supabase.anonKey=<clave anon>
   ```

   También sirven las variables de entorno `REGTIME_SUPABASE_URL` y `REGTIME_SUPABASE_ANON_KEY` al compilar.
6. Recompila la app e inicia sesión en **Métricas → Respaldo en la nube**.

## Qué se sube

- Todas las tablas con columnas de sincronización (incluidos los strikes de la Fase 6, solo como evento) excepto `zonas_contexto` y `zonas_wifi` (privacidad de ubicación). Nunca se suben fotos, audio ni capturas: no existen en la base.
- Cada fila lleva `user_id = auth.uid()` y RLS limita lectura y escritura al propio usuario. Sin políticas de borrado: los borrados son lógicos (`deleted_at`).
- El esquema remoto no tiene claves foráneas ni CHECKs: las reglas se validan en el teléfono.

## Cambios de esquema

Cada versión nueva de Room que toque una tabla sincronizada necesita una migración nueva aquí. `SupabaseMigracionTest` compara las columnas de `android/app/schemas/.../<versión>.json` con estas migraciones y falla si se desalinean.
