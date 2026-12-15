-- RegTime: copia en la nube de la base local (ADR-002, ADR-004). Generado desde
-- android/app/schemas/com.regtime.data.db.AppDatabase/5.json; cada cambio de esquema en Room
-- necesita una migración nueva aquí (SupabaseMigracionTest compara ambos).
--
-- * La nube es copia: el teléfono sube por upsert (ON CONFLICT user_id + clave) y nunca descarga.
-- * Cada fila pertenece a un usuario: user_id = auth.uid() por defecto y RLS en todas las tablas.
-- * Sin claves foráneas ni CHECKs: las reglas se validan en el teléfono y los lotes llegan por tabla.
-- * Tipos espejo de SQLite: INTEGER -> bigint (booleanos 0/1 y epoch ms), REAL -> double precision,
--   TEXT -> text; las fechas lógicas 'YYYY-MM-DD' -> date.
-- * No se suben zonas_contexto ni zonas_wifi (privacidad de ubicación) ni la columna synced_version.

create table public.perfiles_horarios (
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  id text not null,
  nombre text not null,
  dias_semana bigint not null,
  es_predeterminado bigint not null,
  hora_despertar text not null,
  hora_limite_noche text not null,
  jornada_inicio text,
  jornada_fin text,
  ventana_ocio_inicio text,
  ventana_ocio_fin text,
  min_tareas bigint not null,
  max_tareas bigint not null,
  rigor_focus text not null,
  intervalo_recordatorio_min bigint not null,
  duracion_concesion_min bigint not null,
  enfriamiento_min_strike3 bigint not null,
  retos_ingles_habilitados bigint not null,
  created_at bigint not null,
  updated_at bigint not null,
  version bigint not null,
  deleted_at bigint,
  primary key (user_id, id)
);
alter table public.perfiles_horarios enable row level security;
create policy "perfiles_horarios: leer las propias" on public.perfiles_horarios for select to authenticated using (user_id = auth.uid());
create policy "perfiles_horarios: insertar las propias" on public.perfiles_horarios for insert to authenticated with check (user_id = auth.uid());
create policy "perfiles_horarios: actualizar las propias" on public.perfiles_horarios for update to authenticated
  using (user_id = auth.uid()) with check (user_id = auth.uid());
revoke all on public.perfiles_horarios from anon;
grant select, insert, update on public.perfiles_horarios to authenticated;

create table public.override_perfil (
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  fecha_logica date not null,
  perfil_id text not null,
  motivo text,
  created_at bigint not null,
  updated_at bigint not null,
  version bigint not null,
  deleted_at bigint,
  primary key (user_id, fecha_logica)
);
alter table public.override_perfil enable row level security;
create policy "override_perfil: leer las propias" on public.override_perfil for select to authenticated using (user_id = auth.uid());
create policy "override_perfil: insertar las propias" on public.override_perfil for insert to authenticated with check (user_id = auth.uid());
create policy "override_perfil: actualizar las propias" on public.override_perfil for update to authenticated
  using (user_id = auth.uid()) with check (user_id = auth.uid());
revoke all on public.override_perfil from anon;
grant select, insert, update on public.override_perfil to authenticated;

create table public.apps_clasificadas (
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  package_name text not null,
  etiqueta text not null,
  categoria text not null,
  es_riesgo_visual bigint not null,
  created_at bigint not null,
  updated_at bigint not null,
  version bigint not null,
  deleted_at bigint,
  primary key (user_id, package_name)
);
alter table public.apps_clasificadas enable row level security;
create policy "apps_clasificadas: leer las propias" on public.apps_clasificadas for select to authenticated using (user_id = auth.uid());
create policy "apps_clasificadas: insertar las propias" on public.apps_clasificadas for insert to authenticated with check (user_id = auth.uid());
create policy "apps_clasificadas: actualizar las propias" on public.apps_clasificadas for update to authenticated
  using (user_id = auth.uid()) with check (user_id = auth.uid());
revoke all on public.apps_clasificadas from anon;
grant select, insert, update on public.apps_clasificadas to authenticated;

create table public.pasos_rutina (
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  id text not null,
  perfil_id text not null,
  orden bigint not null,
  nombre text not null,
  tipo_validacion text not null,
  segundos_minimos bigint,
  activo bigint not null,
  created_at bigint not null,
  updated_at bigint not null,
  version bigint not null,
  deleted_at bigint,
  primary key (user_id, id)
);
alter table public.pasos_rutina enable row level security;
create policy "pasos_rutina: leer las propias" on public.pasos_rutina for select to authenticated using (user_id = auth.uid());
create policy "pasos_rutina: insertar las propias" on public.pasos_rutina for insert to authenticated with check (user_id = auth.uid());
create policy "pasos_rutina: actualizar las propias" on public.pasos_rutina for update to authenticated
  using (user_id = auth.uid()) with check (user_id = auth.uid());
revoke all on public.pasos_rutina from anon;
grant select, insert, update on public.pasos_rutina to authenticated;

create table public.registro_rutina (
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  id text not null,
  fecha_logica date not null,
  paso_id text not null,
  estado text not null,
  metodo_usado text,
  motivo_alternativa text,
  evidencia_json text,
  completado_en bigint,
  created_at bigint not null,
  updated_at bigint not null,
  version bigint not null,
  deleted_at bigint,
  primary key (user_id, id)
);
alter table public.registro_rutina enable row level security;
create policy "registro_rutina: leer las propias" on public.registro_rutina for select to authenticated using (user_id = auth.uid());
create policy "registro_rutina: insertar las propias" on public.registro_rutina for insert to authenticated with check (user_id = auth.uid());
create policy "registro_rutina: actualizar las propias" on public.registro_rutina for update to authenticated
  using (user_id = auth.uid()) with check (user_id = auth.uid());
revoke all on public.registro_rutina from anon;
grant select, insert, update on public.registro_rutina to authenticated;

create table public.checkins_nocturnos (
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  fecha_logica_objetivo date not null,
  perfil_id text not null,
  realizado_en bigint not null,
  a_tiempo bigint not null,
  created_at bigint not null,
  updated_at bigint not null,
  version bigint not null,
  deleted_at bigint,
  primary key (user_id, fecha_logica_objetivo)
);
alter table public.checkins_nocturnos enable row level security;
create policy "checkins_nocturnos: leer las propias" on public.checkins_nocturnos for select to authenticated using (user_id = auth.uid());
create policy "checkins_nocturnos: insertar las propias" on public.checkins_nocturnos for insert to authenticated with check (user_id = auth.uid());
create policy "checkins_nocturnos: actualizar las propias" on public.checkins_nocturnos for update to authenticated
  using (user_id = auth.uid()) with check (user_id = auth.uid());
revoke all on public.checkins_nocturnos from anon;
grant select, insert, update on public.checkins_nocturnos to authenticated;

create table public.tareas_diarias (
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  id text not null,
  fecha_logica date not null,
  titulo text not null,
  categoria text not null,
  tipo_validacion text not null,
  minutos_requeridos bigint,
  zona_requerida_id text,
  apps_permitidas_json text,
  requerida_para_ocio bigint not null,
  es_critica bigint not null,
  hora_limite bigint,
  origen text not null,
  estado text not null,
  evidencia_json text,
  nota_cierre text,
  es_tardia bigint not null,
  motivo_posposicion text,
  completada_en bigint,
  created_at bigint not null,
  updated_at bigint not null,
  version bigint not null,
  deleted_at bigint,
  primary key (user_id, id)
);
alter table public.tareas_diarias enable row level security;
create policy "tareas_diarias: leer las propias" on public.tareas_diarias for select to authenticated using (user_id = auth.uid());
create policy "tareas_diarias: insertar las propias" on public.tareas_diarias for insert to authenticated with check (user_id = auth.uid());
create policy "tareas_diarias: actualizar las propias" on public.tareas_diarias for update to authenticated
  using (user_id = auth.uid()) with check (user_id = auth.uid());
revoke all on public.tareas_diarias from anon;
grant select, insert, update on public.tareas_diarias to authenticated;

create table public.sesiones_foco (
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  id text not null,
  tarea_id text not null,
  fecha_logica date not null,
  estado text not null,
  rigor_aplicado text not null,
  segundos_validos bigint not null,
  interrupciones_app bigint not null,
  iniciado_en bigint not null,
  finalizado_en bigint,
  created_at bigint not null,
  updated_at bigint not null,
  version bigint not null,
  deleted_at bigint,
  primary key (user_id, id)
);
alter table public.sesiones_foco enable row level security;
create policy "sesiones_foco: leer las propias" on public.sesiones_foco for select to authenticated using (user_id = auth.uid());
create policy "sesiones_foco: insertar las propias" on public.sesiones_foco for insert to authenticated with check (user_id = auth.uid());
create policy "sesiones_foco: actualizar las propias" on public.sesiones_foco for update to authenticated
  using (user_id = auth.uid()) with check (user_id = auth.uid());
revoke all on public.sesiones_foco from anon;
grant select, insert, update on public.sesiones_foco to authenticated;

create table public.intervalos_foco (
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  id text not null,
  sesion_id text not null,
  inicio_en bigint not null,
  fin_en bigint,
  inicio_elapsed bigint not null,
  fin_elapsed bigint,
  boot_count bigint not null,
  valido bigint not null,
  motivo_cierre text,
  created_at bigint not null,
  updated_at bigint not null,
  version bigint not null,
  deleted_at bigint,
  primary key (user_id, id)
);
alter table public.intervalos_foco enable row level security;
create policy "intervalos_foco: leer las propias" on public.intervalos_foco for select to authenticated using (user_id = auth.uid());
create policy "intervalos_foco: insertar las propias" on public.intervalos_foco for insert to authenticated with check (user_id = auth.uid());
create policy "intervalos_foco: actualizar las propias" on public.intervalos_foco for update to authenticated
  using (user_id = auth.uid()) with check (user_id = auth.uid());
revoke all on public.intervalos_foco from anon;
grant select, insert, update on public.intervalos_foco to authenticated;

create table public.recordatorios_obligacion (
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  id text not null,
  tarea_id text not null,
  mostrado_en bigint not null,
  respuesta text,
  created_at bigint not null,
  updated_at bigint not null,
  version bigint not null,
  deleted_at bigint,
  primary key (user_id, id)
);
alter table public.recordatorios_obligacion enable row level security;
create policy "recordatorios_obligacion: leer las propias" on public.recordatorios_obligacion for select to authenticated using (user_id = auth.uid());
create policy "recordatorios_obligacion: insertar las propias" on public.recordatorios_obligacion for insert to authenticated with check (user_id = auth.uid());
create policy "recordatorios_obligacion: actualizar las propias" on public.recordatorios_obligacion for update to authenticated
  using (user_id = auth.uid()) with check (user_id = auth.uid());
revoke all on public.recordatorios_obligacion from anon;
grant select, insert, update on public.recordatorios_obligacion to authenticated;

create table public.concesiones_ocio (
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  id text not null,
  fecha_logica date not null,
  package_name text,
  desde bigint not null,
  hasta bigint not null,
  hasta_elapsed bigint not null,
  boot_count bigint not null,
  origen text not null,
  revocada_en bigint,
  created_at bigint not null,
  updated_at bigint not null,
  version bigint not null,
  deleted_at bigint,
  primary key (user_id, id)
);
alter table public.concesiones_ocio enable row level security;
create policy "concesiones_ocio: leer las propias" on public.concesiones_ocio for select to authenticated using (user_id = auth.uid());
create policy "concesiones_ocio: insertar las propias" on public.concesiones_ocio for insert to authenticated with check (user_id = auth.uid());
create policy "concesiones_ocio: actualizar las propias" on public.concesiones_ocio for update to authenticated
  using (user_id = auth.uid()) with check (user_id = auth.uid());
revoke all on public.concesiones_ocio from anon;
grant select, insert, update on public.concesiones_ocio to authenticated;

create table public.retos_ingles (
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  id text not null,
  termino text not null,
  significado_o_pista text not null,
  ejemplo_contexto text,
  nivel text not null,
  modalidad_preferida text not null,
  caja_leitner bigint not null,
  proxima_practica_en bigint,
  aciertos bigint not null,
  intentos bigint not null,
  ultima_practica_en bigint,
  created_at bigint not null,
  updated_at bigint not null,
  version bigint not null,
  deleted_at bigint,
  primary key (user_id, id)
);
alter table public.retos_ingles enable row level security;
create policy "retos_ingles: leer las propias" on public.retos_ingles for select to authenticated using (user_id = auth.uid());
create policy "retos_ingles: insertar las propias" on public.retos_ingles for insert to authenticated with check (user_id = auth.uid());
create policy "retos_ingles: actualizar las propias" on public.retos_ingles for update to authenticated
  using (user_id = auth.uid()) with check (user_id = auth.uid());
revoke all on public.retos_ingles from anon;
grant select, insert, update on public.retos_ingles to authenticated;

create table public.intentos_reto (
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  id text not null,
  reto_id text not null,
  ocurrido_en bigint not null,
  modalidad text not null,
  respuesta_normalizada text,
  aprobado bigint not null,
  package_solicitado text,
  concesion_id text,
  created_at bigint not null,
  updated_at bigint not null,
  version bigint not null,
  deleted_at bigint,
  primary key (user_id, id)
);
alter table public.intentos_reto enable row level security;
create policy "intentos_reto: leer las propias" on public.intentos_reto for select to authenticated using (user_id = auth.uid());
create policy "intentos_reto: insertar las propias" on public.intentos_reto for insert to authenticated with check (user_id = auth.uid());
create policy "intentos_reto: actualizar las propias" on public.intentos_reto for update to authenticated
  using (user_id = auth.uid()) with check (user_id = auth.uid());
revoke all on public.intentos_reto from anon;
grant select, insert, update on public.intentos_reto to authenticated;

create table public.eventos_auditoria (
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  id text not null,
  ocurrido_en bigint not null,
  fecha_logica date not null,
  tipo text not null,
  entidad text,
  entidad_id text,
  de_estado text,
  a_estado text,
  motivo text,
  payload_json text,
  created_at bigint not null,
  updated_at bigint not null,
  version bigint not null,
  deleted_at bigint,
  primary key (user_id, id)
);
alter table public.eventos_auditoria enable row level security;
create policy "eventos_auditoria: leer las propias" on public.eventos_auditoria for select to authenticated using (user_id = auth.uid());
create policy "eventos_auditoria: insertar las propias" on public.eventos_auditoria for insert to authenticated with check (user_id = auth.uid());
create policy "eventos_auditoria: actualizar las propias" on public.eventos_auditoria for update to authenticated
  using (user_id = auth.uid()) with check (user_id = auth.uid());
revoke all on public.eventos_auditoria from anon;
grant select, insert, update on public.eventos_auditoria to authenticated;

create table public.resumen_jornada (
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  fecha_logica date not null,
  perfil_id text not null,
  checkin_a_tiempo bigint not null,
  modo_estricto bigint not null,
  rutina_ok bigint not null,
  tareas_verificadas bigint not null,
  tareas_totales bigint not null,
  minutos_foco bigint not null,
  retos_aprobados bigint not null,
  strikes bigint not null,
  manipulaciones bigint not null,
  minutos_entretenimiento bigint,
  cerrado_en bigint not null,
  created_at bigint not null,
  updated_at bigint not null,
  version bigint not null,
  deleted_at bigint,
  primary key (user_id, fecha_logica)
);
alter table public.resumen_jornada enable row level security;
create policy "resumen_jornada: leer las propias" on public.resumen_jornada for select to authenticated using (user_id = auth.uid());
create policy "resumen_jornada: insertar las propias" on public.resumen_jornada for insert to authenticated with check (user_id = auth.uid());
create policy "resumen_jornada: actualizar las propias" on public.resumen_jornada for update to authenticated
  using (user_id = auth.uid()) with check (user_id = auth.uid());
revoke all on public.resumen_jornada from anon;
grant select, insert, update on public.resumen_jornada to authenticated;
