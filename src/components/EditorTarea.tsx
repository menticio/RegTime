import React, {useEffect, useState} from 'react';
import {Switch} from 'react-native';
import GuardModule, {type AppInstalada, type TareaNativa, type ZonaNativa} from '../native/NativeGuardModule';
import {
  CATEGORIA_TAREA_TEXTO,
  VALIDACION_TAREA_TEXTO,
  type CategoriaTarea,
  type TipoValidacionTarea,
} from '../native/types';
import {normalizarHora} from '../utils/hora';
import {Campo, Chip, Fila, Tarjeta, Texto} from './ui';

export type BorradorTarea = {
  titulo: string;
  categoria: CategoriaTarea;
  validacion: TipoValidacionTarea;
  minutos: string;
  apps: string[];
  zonaId: string;
  requerida: boolean;
  critica: boolean;
  horaLimite: string;
};

export const borradorVacio = (categoria: CategoriaTarea = 'PROYECTO'): BorradorTarea => ({
  titulo: '',
  categoria,
  validacion: 'CONFIRMACION',
  minutos: '25',
  apps: [],
  zonaId: '',
  requerida: false,
  critica: false,
  horaLimite: '',
});

/** Convierte el borrador al contrato. Solo normaliza formato: las reglas las valida Kotlin. */
export function aTareaNativa(b: BorradorTarea): TareaNativa | string {
  const hora = normalizarHora(b.horaLimite);
  if (hora === null) {
    return `Hora límite inválida en «${b.titulo || 'sin título'}» (usa HH:MM)`;
  }
  const focus = b.validacion === 'FOCUS_TIMER';
  return {
    id: '',
    titulo: b.titulo,
    categoria: b.categoria,
    tipoValidacion: b.validacion,
    requeridaParaOcio: b.requerida,
    esCritica: b.categoria === 'EMPRESA' && b.critica,
    horaLimite: b.categoria === 'EMPRESA' ? hora : '',
    estado: '',
    minutosRequeridos: focus ? Number(b.minutos) || 0 : 0,
    appsPermitidas: focus ? b.apps : [],
    origen: '',
    esTardia: false,
    motivoPosposicion: '',
    zonaRequeridaId: b.validacion === 'UBICACION' ? b.zonaId : '',
  };
}

export function EditorTarea({
  etiqueta,
  valor,
  onChange,
}: {
  etiqueta: string;
  valor: BorradorTarea;
  onChange: (cambio: Partial<BorradorTarea>) => void;
}) {
  return (
    <Tarjeta>
      <Campo etiqueta={etiqueta} value={valor.titulo} onChangeText={v => onChange({titulo: v})} />
      <Fila>
        {(Object.keys(CATEGORIA_TAREA_TEXTO) as CategoriaTarea[]).map(c => (
          <Chip key={c} texto={CATEGORIA_TAREA_TEXTO[c]} activo={valor.categoria === c} onPress={() => onChange({categoria: c})} />
        ))}
      </Fila>
      <Texto tono="suave">Cómo se valida</Texto>
      <Fila>
        {(Object.keys(VALIDACION_TAREA_TEXTO) as TipoValidacionTarea[]).map(v => (
          <Chip key={v} texto={VALIDACION_TAREA_TEXTO[v]} activo={valor.validacion === v} onPress={() => onChange({validacion: v})} />
        ))}
      </Fila>
      {valor.validacion === 'FOCUS_TIMER' && (
        <>
          <Campo
            etiqueta="Minutos de foco"
            keyboardType="number-pad"
            value={valor.minutos}
            onChangeText={v => onChange({minutos: v.replace(/\D/g, '')})}
          />
          <SelectorApps seleccion={valor.apps} onChange={apps => onChange({apps})} />
        </>
      )}
      {valor.validacion === 'UBICACION' && <SelectorZona seleccion={valor.zonaId} onChange={zonaId => onChange({zonaId})} />}
      <Fila>
        <Texto tono="suave">★ Requerida para ocio</Texto>
        <Switch value={valor.requerida} onValueChange={v => onChange({requerida: v})} />
      </Fila>
      {valor.categoria === 'EMPRESA' && (
        <>
          <Fila>
            <Texto tono="suave">Crítica (bloquea el ocio si vence)</Texto>
            <Switch value={valor.critica} onValueChange={v => onChange({critica: v})} />
          </Fila>
          <Campo
            etiqueta={valor.critica ? 'Hora límite (HH:MM)' : 'Hora límite (HH:MM, opcional)'}
            value={valor.horaLimite}
            onChangeText={v => onChange({horaLimite: v})}
          />
        </>
      )}
    </Tarjeta>
  );
}

/** Lista blanca del Focus Timer: apps que se pueden usar durante la sesión (además de Trabajo). */
function SelectorApps({seleccion, onChange}: {seleccion: string[]; onChange: (apps: string[]) => void}) {
  const [apps, setApps] = useState<AppInstalada[]>([]);

  useEffect(() => {
    GuardModule.listarAppsInstaladas()
      .then(lista => setApps(lista.filter(a => a.categoria !== 'ENTRETENIMIENTO' && a.categoria !== 'TRABAJO')))
      .catch(() => setApps([]));
  }, []);

  const alternar = (pkg: string) =>
    onChange(seleccion.includes(pkg) ? seleccion.filter(p => p !== pkg) : [...seleccion, pkg]);

  return (
    <>
      <Texto tono="suave">Apps permitidas además de las de Trabajo</Texto>
      <Fila>
        {apps.map(a => (
          <Chip key={a.packageName} texto={a.label} activo={seleccion.includes(a.packageName)} onPress={() => alternar(a.packageName)} />
        ))}
      </Fila>
    </>
  );
}

/** Zona donde se valida una tarea UBICACION (se configuran en la pestaña Zonas). */
function SelectorZona({seleccion, onChange}: {seleccion: string; onChange: (zonaId: string) => void}) {
  const [zonas, setZonas] = useState<ZonaNativa[]>([]);

  useEffect(() => {
    GuardModule.listarZonas()
      .then(setZonas)
      .catch(() => setZonas([]));
  }, []);

  return (
    <>
      <Texto tono="suave">Zona donde se valida</Texto>
      {zonas.length === 0 && <Texto tono="aviso">Primero crea una zona en la pestaña Zonas.</Texto>}
      <Fila>
        {zonas.map(z => (
          <Chip key={z.id} texto={z.nombre} activo={seleccion === z.id} onPress={() => onChange(z.id)} />
        ))}
      </Fila>
    </>
  );
}
