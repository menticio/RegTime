import React, {useCallback, useEffect, useState} from 'react';
import {ScrollView} from 'react-native';
import {Boton, Campo, Fila, MensajeError, Seccion, Tarjeta, Texto, Titulo} from '../components/ui';
import GuardModule, {type FocusNativo, type TareaNativa} from '../native/NativeGuardModule';
import {mensajeDeError} from '../native/errors';
import {ESTADO_SESION_TEXTO, ESTADO_TEXTO, RIGOR_TEXTO} from '../native/types';
import {estilosPantalla} from './estilos';

/** Contrato §4: como máximo una consulta por segundo y solo con la pantalla montada. */
const REFRESCO_MS = 1000;

export function formatoDuracion(segundos: number): string {
  const s = Math.max(0, Math.floor(segundos));
  const h = Math.floor(s / 3600);
  const m = Math.floor((s % 3600) / 60);
  const ss = String(s % 60).padStart(2, '0');
  return h > 0 ? `${h}:${String(m).padStart(2, '0')}:${ss}` : `${m}:${ss}`;
}

/** CU-04. El tiempo lo calcula Kotlin desde intervalos persistidos; aquí solo se muestra. */
export default function FocusTimerScreen() {
  const [focus, setFocus] = useState<FocusNativo | null>(null);
  const [tareas, setTareas] = useState<TareaNativa[]>([]);
  const [nota, setNota] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [ok, setOk] = useState<string | null>(null);

  const cargar = useCallback(async () => {
    try {
      const f = await GuardModule.getFocus();
      setFocus(f.sesionId ? f : null);
      if (!f.sesionId) {
        setTareas(await GuardModule.getTareasHoy());
      }
    } catch (e) {
      setError(mensajeDeError(e));
    }
  }, []);

  const viva = focus !== null;
  useEffect(() => {
    cargar();
    if (!viva) {
      return;
    }
    const id = setInterval(cargar, REFRESCO_MS);
    return () => clearInterval(id);
  }, [cargar, viva]);

  const accion = async (fn: () => Promise<unknown>, mensaje?: string) => {
    try {
      await fn();
      setError(null);
      setOk(mensaje ?? null);
      await cargar();
    } catch (e) {
      setOk(null);
      setError(mensajeDeError(e));
    }
  };

  const pendientes = tareas.filter(
    t => t.tipoValidacion === 'FOCUS_TIMER' && t.estado !== 'VERIFICADA' && t.estado !== 'EN_PROGRESO',
  );

  return (
    <ScrollView contentContainerStyle={estilosPantalla.contenido}>
      <Titulo>Focus Timer</Titulo>
      <MensajeError mensaje={error} />
      {ok && <Texto tono="bien">{ok}</Texto>}

      {focus ? (
        <Tarjeta>
          <Texto>{focus.tareaTitulo}</Texto>
          <Titulo>
            {formatoDuracion(focus.segundosValidos)} / {formatoDuracion(focus.segundosRequeridos)}
          </Titulo>
          <Texto tono={focus.estado === 'LISTA_PARA_CIERRE' ? 'bien' : focus.estado === 'ACTIVA' ? 'normal' : 'aviso'}>
            {focus.enPausa ? 'En pausa' : (ESTADO_SESION_TEXTO[focus.estado] ?? focus.estado)}
          </Texto>
          <Texto tono="suave">
            Rigor {RIGOR_TEXTO[focus.rigor] ?? focus.rigor} · Interrupciones: {focus.interrupciones}
          </Texto>
          <Texto tono="suave">
            Solo cuentan la pantalla apagada, RegTime y las apps de Trabajo o de la lista blanca de la tarea.
          </Texto>

          {focus.estado === 'LISTA_PARA_CIERRE' ? (
            <>
              <Campo etiqueta="Nota breve de lo que hiciste" value={nota} onChangeText={setNota} />
              <Boton
                titulo="Cerrar y verificar tarea"
                onPress={() =>
                  accion(async () => {
                    await GuardModule.cerrarFocus(nota);
                    setNota('');
                  }, 'Tarea verificada')
                }
              />
            </>
          ) : (
            <Fila>
              {focus.enPausa || focus.estado === 'PAUSADA_POR_APP' ? (
                <Boton titulo="Reanudar" onPress={() => accion(GuardModule.reanudarFocus)} />
              ) : (
                <Boton titulo="Pausar" variante="secundario" onPress={() => accion(GuardModule.pausarFocus)} />
              )}
              <Boton
                titulo="Cancelar sesión"
                variante="secundario"
                onPress={() => accion(GuardModule.cancelarFocus, 'Sesión cancelada: la tarea vuelve a pendiente')}
              />
            </Fila>
          )}
        </Tarjeta>
      ) : (
        <Seccion titulo="Tareas con Focus Timer">
          {pendientes.length === 0 && (
            <Texto tono="suave">No hay tareas de foco pendientes hoy. Créalas en el check-in o como obligación nueva en Hoy.</Texto>
          )}
          {pendientes.map(t => (
            <Tarjeta key={t.id}>
              <Texto>
                {t.titulo}
                {t.requeridaParaOcio ? ' ★' : ''}
              </Texto>
              <Texto tono="suave">
                {t.minutosRequeridos} min · {ESTADO_TEXTO[t.estado] ?? t.estado}
              </Texto>
              <Boton titulo="Iniciar foco" onPress={() => accion(() => GuardModule.iniciarFocus(t.id))} />
            </Tarjeta>
          ))}
        </Seccion>
      )}
    </ScrollView>
  );
}
