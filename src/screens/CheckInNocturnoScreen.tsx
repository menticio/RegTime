import React, {useState} from 'react';
import {ScrollView} from 'react-native';
import {aTareaNativa, borradorVacio, EditorTarea, type BorradorTarea} from '../components/EditorTarea';
import {Boton, Fila, MensajeError, Seccion, Texto, Titulo} from '../components/ui';
import GuardModule, {type TareaNativa} from '../native/NativeGuardModule';
import {mensajeDeError} from '../native/errors';
import {useEstadoDia} from '../native/useEstadoDia';
import {estilosPantalla} from './estilos';

const nueva = () => borradorVacio();

export default function CheckInNocturnoScreen() {
  const {estado, refrescar} = useEstadoDia();
  const [tareas, setTareas] = useState<BorradorTarea[]>([nueva(), nueva(), nueva()]);
  const [error, setError] = useState<string | null>(null);
  const [ok, setOk] = useState<string | null>(null);

  const editar = (i: number, cambio: Partial<BorradorTarea>) =>
    setTareas(prev => prev.map((t, j) => (j === i ? {...t, ...cambio} : t)));

  const enviar = async () => {
    const payload: TareaNativa[] = [];
    for (const t of tareas) {
      const tarea = aTareaNativa(t);
      if (typeof tarea === 'string') {
        setError(tarea);
        return;
      }
      payload.push(tarea);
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
        <EditorTarea key={i} etiqueta={`Tarea ${i + 1}`} valor={t} onChange={c => editar(i, c)} />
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
