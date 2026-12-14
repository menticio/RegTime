import React, {useCallback, useEffect, useState} from 'react';
import {ScrollView} from 'react-native';
import {Boton, MensajeError, Seccion, Tarjeta, Texto, Titulo} from '../components/ui';
import GuardModule, {type TareaNativa} from '../native/NativeGuardModule';
import {mensajeDeError} from '../native/errors';
import {ESTADO_TEXTO, FASE_TEXTO, FRANJA_TEXTO, MOTIVO_TEXTO} from '../native/types';
import {useEstadoDia} from '../native/useEstadoDia';
import {formatoHora} from '../utils/hora';
import {estilosPantalla} from './estilos';

export default function HomeEstadoScreen({irA}: {irA: (tab: string) => void}) {
  const {estado, error, refrescar} = useEstadoDia();
  const [tareas, setTareas] = useState<TareaNativa[]>([]);
  const [errorAccion, setErrorAccion] = useState<string | null>(null);

  const cargarTareas = useCallback(async () => {
    try {
      setTareas(await GuardModule.getTareasHoy());
    } catch (e) {
      setErrorAccion(mensajeDeError(e));
    }
  }, []);

  useEffect(() => {
    cargarTareas();
  }, [cargarTareas, estado]);

  const confirmar = async (id: string) => {
    try {
      await GuardModule.confirmarTarea(id, '');
      setErrorAccion(null);
      await refrescar();
    } catch (e) {
      setErrorAccion(mensajeDeError(e));
    }
  };

  return (
    <ScrollView contentContainerStyle={estilosPantalla.contenido}>
      <Titulo>Hoy</Titulo>
      <MensajeError mensaje={error ?? errorAccion} />
      {estado && (
        <>
          <Tarjeta>
            <Texto>{FASE_TEXTO[estado.fase] ?? estado.fase}</Texto>
            <Texto tono="suave">
              {estado.fechaLogica} · {FRANJA_TEXTO[estado.franja] ?? estado.franja} · Perfil {estado.perfilNombre}
            </Texto>
            {estado.modoEstricto && <Texto tono="aviso">Modo estricto activo (no hubo check-in a tiempo)</Texto>}
            {estado.concesionHastaMs > 0 && (
              <Texto tono="bien">Ocio concedido hasta las {formatoHora(estado.concesionHastaMs)}</Texto>
            )}
          </Tarjeta>

          <Seccion titulo="Qué falta para el ocio">
            {estado.motivosSinOcio.length === 0 ? (
              <Texto tono="bien">Nada: el ocio está disponible.</Texto>
            ) : (
              estado.motivosSinOcio.map(m => (
                <Texto key={m} tono="mal">
                  • {MOTIVO_TEXTO[m] ?? m}
                </Texto>
              ))
            )}
          </Seccion>

          <Seccion titulo={`Rutina (${estado.pasosCompletados}/${estado.pasosTotales})`}>
            <Boton titulo="Ir a la rutina" variante="secundario" onPress={() => irA('rutina')} />
          </Seccion>

          <Seccion titulo={`Tareas (${estado.tareasVerificadas}/${estado.tareasTotales})`}>
            {tareas.length === 0 && <Texto tono="suave">No hay tareas registradas para hoy.</Texto>}
            {tareas.map(t => (
              <Tarjeta key={t.id}>
                <Texto>
                  {t.titulo}
                  {t.requeridaParaOcio ? ' ★' : ''}
                </Texto>
                <Texto tono={t.estado === 'VERIFICADA' ? 'bien' : 'suave'}>{ESTADO_TEXTO[t.estado] ?? t.estado}</Texto>
                {t.estado !== 'VERIFICADA' && t.tipoValidacion === 'CONFIRMACION' && (
                  <Boton titulo="Marcar como hecha" onPress={() => confirmar(t.id)} />
                )}
              </Tarjeta>
            ))}
          </Seccion>

          <Seccion titulo="Check-in nocturno">
            <Texto tono={estado.checkinEstaNocheHecho ? 'bien' : 'suave'}>
              {estado.checkinEstaNocheHecho ? 'Lista de mañana registrada' : `Pendiente para ${estado.fechaCheckinObjetivo}`}
            </Texto>
            <Boton titulo="Abrir check-in" variante="secundario" onPress={() => irA('checkin')} />
          </Seccion>
        </>
      )}
      <Boton titulo="Refrescar" variante="secundario" onPress={refrescar} />
    </ScrollView>
  );
}
