import React, {useCallback, useEffect, useState} from 'react';
import {ScrollView, StyleSheet, View} from 'react-native';
import {aTareaNativa, borradorVacio, EditorTarea, type BorradorTarea} from '../components/EditorTarea';
import {Boton, Campo, colores, Etiqueta, Fila, MensajeError, Seccion, Tarjeta, Texto, Titulo} from '../components/ui';
import GuardModule, {type EstadoDiaNativo, type TareaNativa} from '../native/NativeGuardModule';
import {codigoDeError, mensajeDeError} from '../native/errors';
import {CONTEXTO_TEXTO, ESTADO_TEXTO, FASE_TEXTO, FRANJA_TEXTO, MOTIVO_TEXTO} from '../native/types';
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
  const [sinSenal, setSinSenal] = useState<string | null>(null);
  const [alternativa, setAlternativa] = useState('');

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

  /** CU-05: valida en la zona; si no hay señal se ofrece la alternativa técnica (RN-06). */
  const validarUbicacion = async (id: string, alternativaTecnica = '') => {
    let resultado = '';
    const ok = await accion(async () => {
      resultado = await GuardModule.completarTareaUbicacion(id, alternativaTecnica);
    });
    if (!ok) {
      return;
    }
    if (resultado === 'SIN_SENAL') {
      setSinSenal(id);
      setErrorAccion('No hubo señal de ubicación. Reintenta o registra la alternativa que completaste.');
    } else {
      setSinSenal(null);
      setAlternativa('');
    }
  };

  /** RF-07: la cámara nativa mide la luz; con poca luz se ofrece la alternativa técnica (RN-06). */
  const validarFoto = async (id: string, alternativaTecnica = '') => {
    let resultado = '';
    try {
      resultado = await GuardModule.completarTareaFoto(id, alternativaTecnica);
    } catch (e) {
      if (codigoDeError(e) !== 'E_CANCELADO') {
        setErrorAccion(mensajeDeError(e));
      }
      return;
    }
    await refrescar();
    if (resultado === 'BAJA_LUZ') {
      setSinSenal(id);
      setErrorAccion('Hay poca luz. Enciende una luz y repite la foto, o registra la alternativa que completaste.');
    } else {
      setSinSenal(null);
      setAlternativa('');
      setErrorAccion(null);
    }
  };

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
          <Tarjeta destacada>
            <View style={est.estadoFila}>
              <View style={[est.luz, {backgroundColor: colorDeFase(estado)}, {boxShadow: `0 0 12px ${colorDeFase(estado)}`}]} />
              <View style={est.estadoTexto}>
                <Texto grande>{FASE_TEXTO[estado.fase] ?? estado.fase}</Texto>
              </View>
            </View>
            <View style={est.etiquetas}>
              <Fila>
                <Etiqueta texto={fechaCorta(estado.fechaLogica)} />
                <Etiqueta texto={FRANJA_TEXTO[estado.franja] ?? estado.franja} />
                <Etiqueta texto={`Perfil ${estado.perfilNombre}`} />
                <Etiqueta
                  texto={CONTEXTO_TEXTO[estado.contexto] ?? estado.contexto}
                  tono={estado.contexto === 'EMPRESA' ? 'aviso' : 'normal'}
                />
              </Fila>
            </View>
            {estado.modoEstricto && <Texto tono="aviso">Modo estricto activo (no hubo check-in a tiempo)</Texto>}
            {estado.enfriamientoHastaMs > 0 && (
              <Texto tono="mal">Ocio bloqueado por strikes hasta las {formatoHora(estado.enfriamientoHastaMs)}</Texto>
            )}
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
                  {abierta && t.tipoValidacion === 'UBICACION' && t.estado !== 'PENDIENTE_VALIDACION_TECNICA' && (
                    <>
                      <Boton titulo="Validar en la zona" onPress={() => validarUbicacion(t.id)} />
                      {sinSenal === t.id && (
                        <>
                          <Campo etiqueta="Alternativa que completaste" value={alternativa} onChangeText={setAlternativa} />
                          <Boton titulo="Registrar alternativa" variante="secundario" onPress={() => validarUbicacion(t.id, alternativa)} />
                        </>
                      )}
                    </>
                  )}
                  {abierta && t.tipoValidacion === 'FOTO' && (
                    <>
                      <Boton titulo="Validar con foto" onPress={() => validarFoto(t.id)} />
                      {sinSenal === t.id && t.estado !== 'PENDIENTE_VALIDACION_TECNICA' && (
                        <>
                          <Campo etiqueta="Alternativa que completaste" value={alternativa} onChangeText={setAlternativa} />
                          <Boton titulo="Registrar alternativa" variante="secundario" onPress={() => validarFoto(t.id, alternativa)} />
                        </>
                      )}
                    </>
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

/** Luz de estado: verde con ocio, rosa con bloqueo por strikes, ámbar en modo estricto, morado en el resto. */
function colorDeFase(estado: EstadoDiaNativo): string {
  if (estado.enfriamientoHastaMs > 0) {
    return colores.mal;
  }
  if (estado.fase === 'OCIO_DISPONIBLE') {
    return colores.bien;
  }
  if (estado.modoEstricto || estado.fase === 'CHECKIN_PENDIENTE_ESTRICTO') {
    return colores.aviso;
  }
  return colores.acento;
}

const DIAS = ['dom', 'lun', 'mar', 'mié', 'jue', 'vie', 'sáb'];
const MESES = ['ene', 'feb', 'mar', 'abr', 'may', 'jun', 'jul', 'ago', 'sep', 'oct', 'nov', 'dic'];

/** «2026-12-15» → «lun 15 dic». Si no tiene ese formato, se muestra tal cual. */
function fechaCorta(fecha: string): string {
  const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(fecha);
  if (!m) {
    return fecha;
  }
  const d = new Date(Number(m[1]), Number(m[2]) - 1, Number(m[3]));
  return `${DIAS[d.getDay()]} ${d.getDate()} ${MESES[d.getMonth()]}`;
}

const est = StyleSheet.create({
  // La luz se alinea con la primera línea del estado aunque este ocupe dos.
  estadoFila: {flexDirection: 'row', alignItems: 'flex-start'},
  luz: {width: 12, height: 12, borderRadius: 6, marginRight: 12, marginTop: 10},
  estadoTexto: {flex: 1},
  etiquetas: {marginTop: 14},
});
