/** Tipos estrictos y textos de UI para los enums que el contrato transporta como string. */

export type Fase = 'CHECKIN_PENDIENTE_ESTRICTO' | 'RUTINA_PENDIENTE' | 'PRODUCTIVA' | 'OCIO_DISPONIBLE';
export type Franja = 'MANANA' | 'JORNADA' | 'TARDE_NOCHE' | 'DESCANSO';
export type CategoriaApp = 'ENTRETENIMIENTO' | 'NEUTRA' | 'TRABAJO' | 'APRENDIZAJE';
export type CategoriaTarea = 'EMPRESA' | 'PROYECTO' | 'HABITO';
export type TipoValidacionPaso = 'TEMPORIZADOR' | 'FOTO' | 'CONFIRMACION';
export type EstadoPaso = 'PENDIENTE' | 'COMPLETADO' | 'PENDIENTE_VALIDACION_TECNICA';

export const FASE_TEXTO: Record<string, string> = {
  CHECKIN_PENDIENTE_ESTRICTO: 'Modo estricto: falta la lista de hoy',
  RUTINA_PENDIENTE: 'Rutina matutina pendiente',
  PRODUCTIVA: 'Fase productiva',
  OCIO_DISPONIBLE: 'Ocio disponible',
};

export const FRANJA_TEXTO: Record<string, string> = {
  MANANA: 'Mañana',
  JORNADA: 'Jornada',
  TARDE_NOCHE: 'Tarde / noche',
  DESCANSO: 'Descanso',
};

export const MOTIVO_TEXTO: Record<string, string> = {
  ENFRIAMIENTO: 'Enfriamiento activo por strikes',
  FOCUS: 'Sesión de foco en curso',
  HORARIO_DESCANSO: 'Es horario de descanso',
  CHECKIN_PENDIENTE: 'Registra primero la lista de hoy',
  RUTINA_PENDIENTE: 'Completa tu rutina matutina',
  OBLIGACION_VENCIDA: 'Tienes una obligación crítica vencida',
  FUERA_DE_VENTANA: 'Fuera de tu ventana de ocio',
  CONTEXTO_LABORAL: 'Estás en la empresa',
  TAREAS_PENDIENTES: 'Faltan tareas requeridas para el ocio',
  CHECKIN_REQUERIDO: 'Haz el check-in de esta noche',
  // Sin concesión tras un reto aprobado (la app no pedía reto en ese momento).
  CONCESION_VIGENTE: 'Ya tenías una concesión de ocio vigente',
  SIN_RESTRICCION: 'Esa app no necesita reto',
  LISTA_DURA: 'Esa app nunca se bloquea',
};

export const CATEGORIA_APP_TEXTO: Record<CategoriaApp, string> = {
  ENTRETENIMIENTO: 'Ocio',
  NEUTRA: 'Neutra',
  TRABAJO: 'Trabajo',
  APRENDIZAJE: 'Aprender',
};

export const CATEGORIA_TAREA_TEXTO: Record<CategoriaTarea, string> = {
  EMPRESA: 'Empresa',
  PROYECTO: 'Proyecto',
  HABITO: 'Hábito',
};

export const ESTADO_TEXTO: Record<string, string> = {
  PENDIENTE: 'Pendiente',
  EN_PROGRESO: 'En progreso',
  VERIFICADA: 'Verificada',
  COMPLETADO: 'Completado',
  PENDIENTE_VALIDACION_TECNICA: 'Validación técnica',
  POSPUESTA: 'Pospuesta',
  VENCIDA: 'Vencida',
};

export type TipoValidacionTarea = 'CONFIRMACION' | 'FOCUS_TIMER' | 'UBICACION' | 'FOTO';

/** Métodos de validación disponibles al crear tareas. */
export const VALIDACION_TAREA_TEXTO: Record<TipoValidacionTarea, string> = {
  CONFIRMACION: 'Confirmación',
  FOCUS_TIMER: 'Focus Timer',
  UBICACION: 'Ubicación',
  FOTO: 'Foto',
};

export type ModalidadReto = 'SELECCION' | 'ESCRITURA' | 'VOZ';

export const MODALIDAD_TEXTO: Record<ModalidadReto, string> = {
  SELECCION: 'Selección',
  ESCRITURA: 'Escritura',
  VOZ: 'Voz',
};

export type TipoZona = 'CASA' | 'EMPRESA';

export const TIPO_ZONA_TEXTO: Record<TipoZona, string> = {
  CASA: 'Casa',
  EMPRESA: 'Empresa',
};

export const CONTEXTO_TEXTO: Record<string, string> = {
  CASA: 'En casa',
  EMPRESA: 'En la empresa',
  TRANSITO: 'En tránsito',
  DESCONOCIDO: 'Lugar desconocido',
};

export const FUENTE_TEXTO: Record<string, string> = {
  WIFI: 'por Wi-Fi',
  GEOCERCA: 'por geocerca',
  NINGUNA: 'sin señal de zona',
};

export const ESTADO_SESION_TEXTO: Record<string, string> = {
  ACTIVA: 'Enfocado',
  PAUSADA_POR_APP: 'Pausada: abriste una app no permitida',
  LISTA_PARA_CIERRE: 'Tiempo cumplido',
};

export const RIGOR_TEXTO: Record<string, string> = {
  PAUSAR: 'Pausar',
  REINICIAR: 'Reiniciar',
};

/** Strike: '' = advertencia (RN-04). */
export const ALCANCE_STRIKE_TEXTO: Record<string, string> = {
  '': 'Advertencia',
  ENFRIAMIENTO: 'Enfriamiento',
  EXTENDIDO_DIA: 'Bloqueo hasta el fin del día',
};
