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
};

export type Permisos = {
  accessibilityEnabled: boolean;
  serviceConnected: boolean;
  serviceConnectedAt: number;
  ignoringBatteryOptimizations: boolean;
  notificationsEnabled: boolean;
  ubicacionPrecisa: boolean;
  ubicacionSegundoPlano: boolean;
  sdkInt: number;
  manufacturer: string;
  model: string;
};

export type AppInstalada = {
  packageName: string;
  label: string;
  /** '' si no está clasificada. */
  categoria: string;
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

  // Apps (RF-02)
  listarAppsInstaladas(): Promise<AppInstalada[]>;
  clasificarApps(apps: AppClasificacion[]): Promise<void>;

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

  // Diagnóstico (Fase 0)
  getSpikeLog(limit: number): Promise<SpikeLogEntry[]>;
  clearSpikeLog(): void;
}

export default TurboModuleRegistry.getEnforcing<Spec>('GuardModule');
