/**
 * Contrato RN ↔ Kotlin (TurboModule + Codegen).
 * Ver Documentation/06-estructura-y-contrato-rn-kotlin.md.
 *
 * Kotlin es la fuente de verdad y valida toda regla anti-trampa; la UI solo presenta.
 * Los enums viajan como string: los tipos estrictos están en src/native/types.ts.
 * Los errores llegan como rechazos con code: E_VALIDACION | E_REGLA | E_NO_ENCONTRADO | E_ESTADO_INVALIDO.
 */
import type {TurboModule} from 'react-native';
import {TurboModuleRegistry} from 'react-native';

export type EstadoDiaNativo = {
  fechaLogica: string;
  fase: string;
  franja: string;
  motivosSinOcio: string[];
  modoEstricto: boolean;
  perfilId: string;
  perfilNombre: string;
  pasosCompletados: number;
  pasosTotales: number;
  tareasVerificadas: number;
  tareasTotales: number;
  checkinEstaNocheHecho: boolean;
  fechaCheckinObjetivo: string;
  /** Epoch ms; -1 si no hay concesión vigente. */
  concesionHastaMs: number;
  /** CASA | EMPRESA | TRANSITO | DESCONOCIDO */
  contexto: string;
  /** Enfriamiento o bloqueo del día por strikes (fila 1); -1 si no hay. */
  enfriamientoHastaMs: number;
};

export type Permisos = {
  accessibilityEnabled: boolean;
  serviceConnected: boolean;
  serviceConnectedAt: number;
  ignoringBatteryOptimizations: boolean;
  notificationsEnabled: boolean;
  ubicacionPrecisa: boolean;
  ubicacionSegundoPlano: boolean;
  /** Acceso a estadísticas de uso (minutos de ocio en las métricas). */
  estadisticasUso: boolean;
  sdkInt: number;
  manufacturer: string;
  model: string;
};

export type AppInstalada = {
  packageName: string;
  label: string;
  /** '' si no está clasificada. */
  categoria: string;
  /** Se escanea con la protección visual (CU-09). */
  esRiesgoVisual: boolean;
};

export type AppClasificacion = {
  packageName: string;
  label: string;
  categoria: string;
};

export type PerfilNativo = {
  id: string;
  nombre: string;
  diasSemana: number;
  esPredeterminado: boolean;
  /** 'HH:MM'; '' = sin valor. */
  horaDespertar: string;
  horaLimiteNoche: string;
  jornadaInicio: string;
  jornadaFin: string;
  ventanaOcioInicio: string;
  ventanaOcioFin: string;
  minTareas: number;
  maxTareas: number;
  rigorFocus: string;
  intervaloRecordatorioMin: number;
  duracionConcesionMin: number;
  enfriamientoMinStrike3: number;
  retosInglesHabilitados: boolean;
};

export type PasoRutinaNativo = {
  /** '' para un paso nuevo. */
  id: string;
  nombre: string;
  tipoValidacion: string;
  /** 0 si no aplica. */
  segundosMinimos: number;
  /** PENDIENTE | COMPLETADO | PENDIENTE_VALIDACION_TECNICA ('' al guardar). */
  estado: string;
  /** Epoch ms del inicio del temporizador; -1 si no se inició. */
  iniciadoEn: number;
};

export type TareaNativa = {
  id: string;
  titulo: string;
  categoria: string;
  tipoValidacion: string;
  requeridaParaOcio: boolean;
  esCritica: boolean;
  /** 'HH:MM' al crear; epoch ms como texto al leer; '' sin hora límite. */
  horaLimite: string;
  estado: string;
  /** FOCUS_TIMER: minutos requeridos; 0 si no aplica. */
  minutosRequeridos: number;
  /** FOCUS_TIMER: lista blanca de package names. */
  appsPermitidas: string[];
  /** CHECKIN_NOCTURNO | AD_HOC ('' al crear). */
  origen: string;
  esTardia: boolean;
  motivoPosposicion: string;
  /** UBICACION: zona requerida; '' si no aplica. */
  zonaRequeridaId: string;
};

export type ZonaNativa = {
  /** '' para una zona nueva. */
  id: string;
  nombre: string;
  /** CASA | EMPRESA */
  tipo: string;
  tieneCoordenadas: boolean;
  latitud: number;
  longitud: number;
  radioMetros: number;
  ssids: string[];
};

export type ContextoNativo = {
  /** CASA | EMPRESA | TRANSITO | DESCONOCIDO */
  contexto: string;
  /** WIFI | GEOCERCA | NINGUNA */
  fuente: string;
  /** '' si no hay Wi-Fi o el SSID es ilegible. */
  ssid: string;
};

export type LecturaNativa = {
  ssid: string;
  tieneUbicacion: boolean;
  latitud: number;
  longitud: number;
  precisionM: number;
  simulada: boolean;
};

export type FocusNativo = {
  /** '' si no hay sesión viva. */
  sesionId: string;
  tareaId: string;
  tareaTitulo: string;
  /** ACTIVA | PAUSADA_POR_APP | LISTA_PARA_CIERRE */
  estado: string;
  rigor: string;
  segundosValidos: number;
  segundosRequeridos: number;
  /** Pausa manual (estado ACTIVA sin intervalo abierto). */
  enPausa: boolean;
  interrupciones: number;
};

export type RetoNativo = {
  retoId: string;
  /** SELECCION | ESCRITURA | VOZ */
  modalidad: string;
  /** Significado en español: el usuario responde con el término en inglés. */
  significado: string;
  /** Ejemplo con el término oculto (____); '' si no hay. */
  ejemplo: string;
  /** Solo SELECCION: cuatro opciones. */
  opciones: string[];
  /** App que se quiere abrir; '' = práctica (no crea concesión). */
  paquete: string;
  /** 1 o 2: el segundo intento llega con pista. */
  intento: number;
  pista: string;
};

export type ResultadoRetoNativo = {
  aprobado: boolean;
  /** Tras el segundo fallo; '' si no aplica. */
  correcta: string;
  /** Tras el primer fallo; '' si no aplica. */
  pista: string;
  /** Tras el segundo fallo: reto nuevo en SELECCION. */
  siguiente: RetoNativo | null;
  /** Epoch ms; -1 si no se creó concesión. */
  concesionHastaMs: number;
  /** Se pidió una app y no hubo concesión: ReasonCode del Gatekeeper; '' si no aplica. */
  sinConcesion: string;
};

export type ProgresoRetosNativo = {
  /** Términos por caja Leitner (índice 0 = caja 1). */
  porCaja: number[];
  total: number;
  aciertosHoy: number;
};

export type ResumenDiaNativo = {
  fechaLogica: string;
  checkinATiempo: boolean;
  modoEstricto: boolean;
  rutinaOk: boolean;
  tareasVerificadas: number;
  tareasTotales: number;
  minutosFoco: number;
  retosAprobados: number;
  strikes: number;
  manipulaciones: number;
  /** -1 sin estadísticas de uso. */
  minutosEntretenimiento: number;
};

export type MetricasNativo = {
  dias: number;
  diasCerrados: number;
  rutinasCumplidas: number;
  checkinsATiempo: number;
  diasModoEstricto: number;
  tareasVerificadas: number;
  tareasTotales: number;
  minutosFoco: number;
  retosAprobados: number;
  strikes: number;
  manipulaciones: number;
  diasLimpios: number;
  /** -1 si ningún día tiene estadísticas de uso. */
  minutosEntretenimiento: number;
  /** Del más reciente al más antiguo. */
  resumenes: ResumenDiaNativo[];
};

export type EstadoSyncNativo = {
  /** La compilación trae URL y clave de Supabase. */
  configurado: boolean;
  /** '' sin sesión. */
  email: string;
  pendientes: number;
  /** Epoch ms; -1 si nunca. */
  ultimoExitoMs: number;
  ultimoError: string;
};

export type StrikeNativo = {
  id: string;
  ciclo: number;
  /** 1–3 */
  numero: number;
  packageName: string;
  puntuacion: number;
  ocurridoEn: number;
  /** '' = advertencia | ENFRIAMIENTO | EXTENDIDO_DIA */
  alcance: string;
  /** Epoch ms; -1 si es advertencia. */
  bloqueadoHasta: number;
  falsoPositivo: boolean;
};

export type ProteccionVisualNativo = {
  /** Hay modelo en assets/modelos (sin él no se escanea). */
  modeloInstalado: boolean;
  /** Servicio de accesibilidad conectado (takeScreenshot). */
  capturaDisponible: boolean;
  umbral: number;
  appsRiesgo: number;
  capturas: number;
  fallidas: number;
  sinCambio: number;
  inferencias: number;
  msInferenciaPromedio: number;
  enAhorro: number;
  strikesHoy: StrikeNativo[];
};

export type SpikeLogEntry = {
  at: number;
  type: string;
  packageName: string;
  latencyMs: number;
};

export interface Spec extends TurboModule {
  ping(): string;

  // Estado y permisos
  getEstadoDia(): Promise<EstadoDiaNativo>;
  getPermisos(): Promise<Permisos>;
  openAccessibilitySettings(): void;
  openAppDetailsSettings(): void;
  requestIgnoreBatteryOptimizations(): void;
  /** Ajustes de acceso a estadísticas de uso (CU-10). */
  openUsageAccessSettings(): void;

  // Apps (RF-02)
  listarAppsInstaladas(): Promise<AppInstalada[]>;
  clasificarApps(apps: AppClasificacion[]): Promise<void>;
  /** CU-09: incluye o excluye la app del escaneo visual. */
  marcarRiesgoVisual(packageName: string, label: string, riesgo: boolean): Promise<void>;

  // Perfiles (CU-01)
  listarPerfiles(): Promise<PerfilNativo[]>;
  guardarPerfil(perfil: PerfilNativo): Promise<PerfilNativo>;

  // Rutina (CU-03)
  getPasosRutina(): Promise<PasoRutinaNativo[]>;
  guardarPasosRutina(pasos: PasoRutinaNativo[]): Promise<void>;
  iniciarPasoRutina(pasoId: string): Promise<void>;
  /** alternativaTecnica: '' = validación directa; texto = alternativa completada (RN-06). */
  completarPasoRutina(pasoId: string, alternativaTecnica: string): Promise<string>;

  /** RF-01: perfilId '' quita el override del día. */
  forzarPerfilHoy(perfilId: string, motivo: string): Promise<void>;
  /** '' si no hay perfil forzado hoy. */
  getPerfilForzadoHoy(): Promise<string>;

  // Check-in y tareas (CU-02, CU-11)
  registrarCheckin(tareas: TareaNativa[]): Promise<string>;
  getTareasHoy(): Promise<TareaNativa[]>;
  confirmarTarea(tareaId: string, nota: string): Promise<string>;
  agregarTareaAdHoc(tarea: TareaNativa): Promise<TareaNativa>;
  posponerTarea(tareaId: string, motivo: string): Promise<string>;
  /** respuesta: SI | AUN_NO | POSPONER (CU-06). */
  responderRecordatorio(tareaId: string, respuesta: string): Promise<string>;

  /** CU-05: VERIFICADA | PENDIENTE_VALIDACION_TECNICA | SIN_SENAL. alternativaTecnica '' = validar ahora. */
  completarTareaUbicacion(tareaId: string, alternativaTecnica: string): Promise<string>;
  // Foto en vivo (RF-07): Kotlin abre la cámara y mide la luz; JS nunca envía la medición.
  /** COMPLETADO | BAJA_LUZ. Rechaza con E_CANCELADO si el usuario cierra la cámara. */
  validarPasoConFoto(pasoId: string): Promise<string>;
  /** VERIFICADA | PENDIENTE_VALIDACION_TECNICA | BAJA_LUZ. alternativaTecnica '' = abrir la cámara. */
  completarTareaFoto(tareaId: string, alternativaTecnica: string): Promise<string>;
  // Retos de inglés (CU-08, RN-10)
  /** packageName '' = práctica; modalidad '' = la preferida del término. */
  solicitarReto(packageName: string, modalidad: string): Promise<RetoNativo>;
  /** En VOZ, respuesta = alternativas de la transcripción separadas por '\n'. */
  responderReto(retoId: string, respuesta: string, modalidad: string): Promise<ResultadoRetoNativo>;
  getProgresoRetos(): Promise<ProgresoRetosNativo>;
  /** Hay reconocimiento de voz en inglés sin conexión. */
  getVozDisponible(): Promise<boolean>;
  /** Escucha una respuesta en inglés (requiere RECORD_AUDIO). */
  escucharIngles(): Promise<string[]>;
  /** Abre la app recién desbloqueada. */
  abrirApp(packageName: string): void;

  // Zonas y contexto (RF-03, CU-05)
  listarZonas(): Promise<ZonaNativa[]>;
  guardarZona(zona: ZonaNativa): Promise<ZonaNativa>;
  eliminarZona(zonaId: string): Promise<void>;
  getContexto(): Promise<ContextoNativo>;
  /** SSID y ubicación actuales para configurar una zona (timeout 15 s). */
  getLecturaActual(): Promise<LecturaNativa>;

  // Focus Timer (CU-04)
  getFocus(): Promise<FocusNativo>;
  iniciarFocus(tareaId: string): Promise<FocusNativo>;
  pausarFocus(): Promise<FocusNativo>;
  reanudarFocus(): Promise<FocusNativo>;
  cancelarFocus(): Promise<void>;
  cerrarFocus(nota: string): Promise<string>;

  // Métricas y respaldo (CU-10, ADR-004)
  /** Últimos `dias` días lógicos cerrados, leídos de la base local. */
  getMetricas(dias: number): Promise<MetricasNativo>;
  getEstadoSync(): Promise<EstadoSyncNativo>;
  /** Sube ahora lo pendiente. Rechaza con E_SYNC si falla. */
  forzarSync(): Promise<EstadoSyncNativo>;
  iniciarSesionNube(email: string, password: string): Promise<EstadoSyncNativo>;
  cerrarSesionNube(): Promise<void>;
  // Protección visual y strikes (CU-09, RN-04)
  getProteccionVisual(): Promise<ProteccionVisualNativo>;
  /** Umbral del modelo (0,5–0,99). */
  setUmbralVisual(umbral: number): void;
  /** FA-02: marca el strike para ajustar el umbral; no lo revierte. */
  reportarFalsoPositivo(strikeId: string): Promise<void>;
  // Diagnóstico (Fase 0)
  getSpikeLog(limit: number): Promise<SpikeLogEntry[]>;
  clearSpikeLog(): void;
}

export default TurboModuleRegistry.getEnforcing<Spec>('GuardModule');
