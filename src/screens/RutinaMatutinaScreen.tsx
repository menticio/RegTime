import React, {useCallback, useEffect, useState} from 'react';
import {ScrollView} from 'react-native';
import {Boton, Campo, Chip, Fila, MensajeError, Seccion, Tarjeta, Texto, Titulo} from '../components/ui';
import GuardModule, {type PasoRutinaNativo} from '../native/NativeGuardModule';
import {mensajeDeError} from '../native/errors';
import {ESTADO_TEXTO} from '../native/types';
import {estilosPantalla} from './estilos';

const TIPOS = [
  {valor: 'CONFIRMACION', texto: 'Confirmar'},
  {valor: 'TEMPORIZADOR', texto: 'Temporizador'},
];

export default function RutinaMatutinaScreen() {
  const [pasos, setPasos] = useState<PasoRutinaNativo[]>([]);
  const [editando, setEditando] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const cargar = useCallback(async () => {
    try {
      setPasos(await GuardModule.getPasosRutina());
    } catch (e) {
      setError(mensajeDeError(e));
    }
  }, []);

  useEffect(() => {
    cargar();
  }, [cargar]);

  /** Devuelve true si la acción tuvo éxito. */
  const accion = async (fn: () => Promise<unknown>): Promise<boolean> => {
    try {
      await fn();
      setError(null);
      await cargar();
      return true;
    } catch (e) {
      setError(mensajeDeError(e));
      return false;
    }
  };

  const editar = (i: number, cambio: Partial<PasoRutinaNativo>) =>
    setPasos(prev => prev.map((p, j) => (j === i ? {...p, ...cambio} : p)));

  if (editando) {
    return (
      <ScrollView contentContainerStyle={estilosPantalla.contenido}>
        <Titulo>Editar rutina</Titulo>
        {pasos.map((p, i) => (
          <Tarjeta key={p.id || `nuevo-${i}`}>
            <Campo etiqueta={`Paso ${i + 1}`} value={p.nombre} onChangeText={v => editar(i, {nombre: v})} />
            <Fila>
              {TIPOS.map(t => (
                <Chip key={t.valor} texto={t.texto} activo={p.tipoValidacion === t.valor} onPress={() => editar(i, {tipoValidacion: t.valor})} />
              ))}
            </Fila>
            {p.tipoValidacion === 'TEMPORIZADOR' && (
              <Campo
                etiqueta="Segundos mínimos"
                keyboardType="number-pad"
                value={p.segundosMinimos ? String(p.segundosMinimos) : ''}
                onChangeText={v => editar(i, {segundosMinimos: Number(v.replace(/\D/g, '')) || 0})}
              />
            )}
            <Boton titulo="Quitar" variante="secundario" onPress={() => setPasos(prev => prev.filter((_, j) => j !== i))} />
          </Tarjeta>
        ))}
        <Boton
          titulo="+ Paso"
          variante="secundario"
          onPress={() =>
            setPasos(prev => [
              ...prev,
              {id: '', nombre: '', tipoValidacion: 'CONFIRMACION', segundosMinimos: 0, estado: '', iniciadoEn: -1},
            ])
          }
        />
        <MensajeError mensaje={error} />
        <Boton titulo="Guardar" onPress={async () => {
            if (await accion(() => GuardModule.guardarPasosRutina(pasos))) {
              setEditando(false);
            }
          }} />
        <Boton titulo="Cancelar" variante="secundario" onPress={() => cargar().then(() => setEditando(false))} />
      </ScrollView>
    );
  }

  return (
    <ScrollView contentContainerStyle={estilosPantalla.contenido}>
      <Titulo>Rutina matutina</Titulo>
      {pasos.length === 0 && <Texto tono="suave">Aún no tienes pasos. Agrégalos con «Editar».</Texto>}
      {pasos.map(p => (
        <Tarjeta key={p.id}>
          <Texto>{p.nombre}</Texto>
          <Texto tono={p.estado === 'COMPLETADO' ? 'bien' : 'suave'}>
            {ESTADO_TEXTO[p.estado] ?? p.estado}
            {p.tipoValidacion === 'TEMPORIZADOR' ? ` · ${p.segundosMinimos} s` : ''}
          </Texto>
          {p.estado === 'PENDIENTE' && (
            <Fila>
              {p.tipoValidacion === 'TEMPORIZADOR' && p.iniciadoEn < 0 ? (
                <Boton titulo="Iniciar" onPress={() => accion(() => GuardModule.iniciarPasoRutina(p.id))} />
              ) : (
                <Boton titulo="Completar" onPress={() => accion(() => GuardModule.completarPasoRutina(p.id, ''))} />
              )}
            </Fila>
          )}
        </Tarjeta>
      ))}
      <MensajeError mensaje={error} />
      <Seccion titulo="">
        <Boton titulo="Editar rutina" variante="secundario" onPress={() => setEditando(true)} />
      </Seccion>
    </ScrollView>
  );
}
