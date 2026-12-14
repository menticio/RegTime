import React, {useState} from 'react';
import {ScrollView, Switch} from 'react-native';
import {Boton, Campo, Chip, Fila, MensajeError, Seccion, Tarjeta, Texto, Titulo} from '../components/ui';
import GuardModule, {type TareaNativa} from '../native/NativeGuardModule';
import {mensajeDeError} from '../native/errors';
import {CATEGORIA_TAREA_TEXTO, type CategoriaTarea} from '../native/types';
import {useEstadoDia} from '../native/useEstadoDia';
import {normalizarHora} from '../utils/hora';
import {estilosPantalla} from './estilos';

type Borrador = {titulo: string; categoria: CategoriaTarea; requerida: boolean; critica: boolean; horaLimite: string};

const nueva = (): Borrador => ({titulo: '', categoria: 'PROYECTO', requerida: false, critica: false, horaLimite: ''});

export default function CheckInNocturnoScreen() {
  const {estado, refrescar} = useEstadoDia();
  const [tareas, setTareas] = useState<Borrador[]>([nueva(), nueva(), nueva()]);
  const [error, setError] = useState<string | null>(null);
  const [ok, setOk] = useState<string | null>(null);

  const editar = (i: number, cambio: Partial<Borrador>) =>
    setTareas(prev => prev.map((t, j) => (j === i ? {...t, ...cambio} : t)));

  const enviar = async () => {
    const payload: TareaNativa[] = [];
    for (const t of tareas) {
      const hora = normalizarHora(t.horaLimite);
      if (hora === null) {
        setError(`Hora límite inválida en «${t.titulo || 'sin título'}»`);
        return;
      }
      payload.push({
        id: '',
        titulo: t.titulo,
        categoria: t.categoria,
        // Fase 1: solo CONFIRMACION; el resto de métodos llega con sus flujos.
        tipoValidacion: 'CONFIRMACION',
        requeridaParaOcio: t.requerida,
        esCritica: t.critica,
        horaLimite: hora,
        estado: '',
        minutosRequeridos: 0,
        appsPermitidas: [],
        origen: '',
        esTardia: false,
        motivoPosposicion: '',
      });
    }
    try {
      const fecha = await GuardModule.registrarCheckin(payload);
      setError(null);
      setOk(`Lista registrada para ${fecha}`);
      setTareas([nueva(), nueva(), nueva()]);
      refrescar();
    } catch (e) {
      setOk(null);
      setError(mensajeDeError(e));
    }
  };

  return (
    <ScrollView contentContainerStyle={estilosPantalla.contenido}>
      <Titulo>Check-in nocturno</Titulo>
      {estado && (
        <Texto tono="suave">
          Tareas para {estado.fechaCheckinObjetivo}. Marca con ★ las que deben estar hechas antes del ocio.
        </Texto>
      )}
      {tareas.map((t, i) => (
        <Tarjeta key={i}>
          <Campo etiqueta={`Tarea ${i + 1}`} value={t.titulo} onChangeText={v => editar(i, {titulo: v})} />
          <Fila>
            {(Object.keys(CATEGORIA_TAREA_TEXTO) as CategoriaTarea[]).map(c => (
              <Chip key={c} texto={CATEGORIA_TAREA_TEXTO[c]} activo={t.categoria === c} onPress={() => editar(i, {categoria: c})} />
            ))}
          </Fila>
          <Fila>
            <Texto tono="suave">★ Requerida para ocio</Texto>
            <Switch value={t.requerida} onValueChange={v => editar(i, {requerida: v})} />
          </Fila>
          {t.categoria === 'EMPRESA' && (
            <>
              <Fila>
                <Texto tono="suave">Crítica</Texto>
                <Switch value={t.critica} onValueChange={v => editar(i, {critica: v})} />
              </Fila>
              <Campo etiqueta="Hora límite (HH:MM, opcional)" value={t.horaLimite} onChangeText={v => editar(i, {horaLimite: v})} />
            </>
          )}
        </Tarjeta>
      ))}
      <Fila>
        <Boton titulo="+ Tarea" variante="secundario" onPress={() => setTareas(p => [...p, nueva()])} />
        {tareas.length > 1 && (
          <Boton titulo="− Quitar última" variante="secundario" onPress={() => setTareas(p => p.slice(0, -1))} />
        )}
      </Fila>
      <MensajeError mensaje={error} />
      {ok && <Texto tono="bien">{ok}</Texto>}
      <Seccion titulo="">
        <Boton titulo="Registrar lista" onPress={enviar} />
      </Seccion>
    </ScrollView>
  );
}
