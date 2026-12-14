import React, {useCallback, useEffect, useState} from 'react';
import {ScrollView} from 'react-native';
import {aTareaNativa, borradorVacio, EditorTarea, type BorradorTarea} from '../components/EditorTarea';
import {Boton, Campo, Fila, MensajeError, Seccion, Tarjeta, Texto, Titulo} from '../components/ui';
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
  const [posponiendo, setPosponiendo] = useState<string | null>(null);
  const [motivo, setMotivo] = useState('');
  const [adHoc, setAdHoc] = useState<BorradorTarea | null>(null);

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

  const accion = async (fn: () => Promise<unknown>) => {
    try {
      await fn();
      setErrorAccion(null);
      await refrescar();
      return true;
    } catch (e) {
      setErrorAccion(mensajeDeError(e));
      return false;
    }
  };

  const confirmar = (id: string) => accion(() => GuardModule.confirmarTarea(id, ''));

  const posponer = async (id: string) => {
    if (await accion(() => GuardModule.posponerTarea(id, motivo))) {
      setPosponiendo(null);
      setMotivo('');
    }
  };

  const agregarAdHoc = async () => {
    if (!adHoc) {
      return;
    }
    const tarea = aTareaNativa(adHoc);
    if (typeof tarea === 'string') {
      setErrorAccion(tarea);
      return;
    }
    if (await accion(() => GuardModule.agregarTareaAdHoc(tarea))) {
      setAdHoc(null);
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
            {tareas.map(t => {
              const abierta = t.estado !== 'VERIFICADA';
              return (
                <Tarjeta key={t.id}>
                  <Texto>
                    {t.titulo}
                    {t.requeridaParaOcio ? ' ★' : ''}
                    {t.esCritica ? ' ⚠' : ''}
                  </Texto>
                  <Texto tono={t.estado === 'VERIFICADA' ? 'bien' : t.estado === 'VENCIDA' ? 'mal' : 'suave'}>
                    {ESTADO_TEXTO[t.estado] ?? t.estado}
                    {t.esTardia ? ' (tardía)' : ''}
                    {t.horaLimite ? ` · límite ${formatoHora(Number(t.horaLimite))}` : ''}
                    {t.tipoValidacion === 'FOCUS_TIMER' ? ` · foco ${t.minutosRequeridos} min` : ''}
                    {t.origen === 'AD_HOC' ? ' · ad hoc' : ''}
                  </Texto>
                  {t.motivoPosposicion !== '' && <Texto tono="suave">Pospuesta: {t.motivoPosposicion}</Texto>}
                  {abierta && t.tipoValidacion === 'CONFIRMACION' && (
                    <Boton titulo="Marcar como hecha" onPress={() => confirmar(t.id)} />
                  )}
                  {abierta && t.tipoValidacion === 'FOCUS_TIMER' && (
                    <Boton titulo={t.estado === 'EN_PROGRESO' ? 'Ver sesión de foco' : 'Iniciar foco'} onPress={() => irA('focus')} />
                  )}
                  {abierta && !t.requeridaParaOcio && t.estado !== 'POSPUESTA' && t.estado !== 'EN_PROGRESO' &&
                    (posponiendo === t.id ? (
                      <>
                        <Campo etiqueta="¿Por qué la pospones? (1 por día)" value={motivo} onChangeText={setMotivo} />
                        <Fila>
                          <Boton titulo="Posponer" onPress={() => posponer(t.id)} />
                          <Boton titulo="Cancelar" variante="secundario" onPress={() => setPosponiendo(null)} />
                        </Fila>
                      </>
                    ) : (
                      <Boton titulo="Posponer" variante="secundario" onPress={() => setPosponiendo(t.id)} />
                    ))}
                </Tarjeta>
              );
            })}
          </Seccion>

          <Seccion titulo="Nueva obligación del día">
            {adHoc ? (
              <>
                <EditorTarea etiqueta="Título" valor={adHoc} onChange={c => setAdHoc({...adHoc, ...c})} />
                <Fila>
                  <Boton titulo="Agregar" onPress={agregarAdHoc} />
                  <Boton titulo="Cancelar" variante="secundario" onPress={() => setAdHoc(null)} />
                </Fila>
              </>
            ) : (
              <Boton titulo="+ Obligación ad hoc" variante="secundario" onPress={() => setAdHoc(borradorVacio('EMPRESA'))} />
            )}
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
