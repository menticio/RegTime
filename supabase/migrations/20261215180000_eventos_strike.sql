-- Fase 6 (Room v6): strikes por contenido explícito. Solo el evento estructurado; nunca la captura.
-- Mismas convenciones que 20261215120000_esquema_inicial.sql.

create table public.eventos_strike (
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  id text not null,
  fecha_logica date not null,
  ciclo bigint not null,
  numero_strike bigint not null,
  package_name text not null,
  puntuacion_modelo double precision not null,
  ocurrido_en bigint not null,
  alcance_bloqueo text,
  bloqueado_hasta bigint,
  bloqueado_hasta_elapsed bigint,
  boot_count bigint,
  reportado_falso_positivo bigint not null,
  created_at bigint not null,
  updated_at bigint not null,
  version bigint not null,
  deleted_at bigint,
  primary key (user_id, id)
);
alter table public.eventos_strike enable row level security;
create policy "eventos_strike: leer las propias" on public.eventos_strike for select to authenticated using (user_id = auth.uid());
create policy "eventos_strike: insertar las propias" on public.eventos_strike for insert to authenticated with check (user_id = auth.uid());
create policy "eventos_strike: actualizar las propias" on public.eventos_strike for update to authenticated
  using (user_id = auth.uid()) with check (user_id = auth.uid());
revoke all on public.eventos_strike from anon;
grant select, insert, update on public.eventos_strike to authenticated;
