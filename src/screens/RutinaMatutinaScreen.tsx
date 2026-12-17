import React, {useCallback, useEffect, useState} from 'react';
import {Boton, Campo, Chip, Fila, MensajeAviso, MensajeError, Pantalla, Seccion, Tarjeta, Texto} from '../components/ui';
import GuardModule, {type PasoRutinaNativo} from '../native/NativeGuardModule';
import {codigoDeError, mensajeDeError} from '../native/errors';
import {ESTADO_TEXTO} from '../native/types';

const TIPOS = [
  {valor: 'CONFIRMACION', texto: 'Confirmar'},
  {valor: 'TEMPORIZADOR', texto: 'Temporizador'},
  {valor: 'FOTO', texto: 'Foto'},
];

export default function RutinaMatutinaScreen() {
  const [pasos, setPasos] = useState<PasoRutinaNativo[]>([]);
  const [editando, setEditando] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [aviso, setAviso] = useState<string | null>(null);
  /** Paso cuya última foto salió oscura: habilita la alternativa (CU-03 FA-01). */
  const [bajaLuz, setBajaLuz] = useState<string | null>(null);
  const [alternativa, setAlternativa] = useState('');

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

  /** RF-07: Kotlin abre la cámara y mide la luz; la foto no se guarda. */
  const tomarFoto = async (pasoId: string) => {
    let resultado = '';
    try {
      resultado = await GuardModule.validarPasoConFoto(pasoId);
    } catch (e) {
      if (codigoDeError(e) !== 'E_CANCELADO') {
        setError(mensajeDeError(e));
      }
      return;
    }
    setError(null);
    if (resultado === 'BAJA_LUZ') {
      setBajaLuz(pasoId);
      setAviso('Hay poca luz: enciende una luz y repite la foto. Si no es posible, registra la alternativa.');
    } else {
      setBajaLuz(null);
      setAviso(null);
      setAlternativa('');
    }
    await cargar();
  };

  const registrarAlternativa = async (pasoId: string) => {
    if (await accion(() => GuardModule.completarPasoRutina(pasoId, alternativa))) {
      setBajaLuz(null);
      setAviso(null);
      setAlternativa('');
    }
  };

  const editar = (i: number, cambio: Partial<PasoRutinaNativo>) => setPasos(prev => prev.map((p, j) => (j === i ? {...p, ...cambio} : p)));

  if (editando) {
    return (
      <Pantalla
        titulo="Editar rutina"
        descripcion="Ordena los pasos de tu mañana y elige cómo se valida cada uno."
        pie={[
          <Boton key="cancelar" titulo="Cancelar" variante="secundario" onPress={() => cargar().then(() => setEditando(false))} />,
          <Boton
            key="guardar"
            titulo="Guardar"
            onPress={async () => {
              if (await accion(() => GuardModule.guardarPasosRutina(pasos))) {
                setEditando(false);
              }
            }}
          />,
        ]}
      >
        <MensajeError mensaje={error} />
        <Seccion titulo={`Pasos · ${pasos.length}`}>
          {pasos.length === 0 && <Texto tono="suave">Sin pasos todavía.</Texto>}
          {pasos.map((p, i) => (
            <Tarjeta key={p.id || `nuevo-${i}`}>
              <Campo etiqueta={`Paso ${i + 1}`} value={p.nombre} onChangeText={v => editar(i, {nombre: v})} />
              <Fila>
                {TIPOS.map(t => (
                  <Chip
                    key={t.valor}
                    texto={t.texto}
                    activo={p.tipoValidacion === t.valor}
                    onPress={() => editar(i, {tipoValidacion: t.valor})}
                  />
                ))}
              </Fila>
              {p.tipoValidacion === 'TEMPORIZADOR' && (
                <Campo
                  etiqueta="Segundos mínimos"
                  keyboardType="number-pad"
                  value={p.segundosMinimos ? String(p.segundosMinimos) : ''}
                  onChangeText={v =>
                    editar(i, {
                      segundosMinimos: Number(v.replace(/\D/g, '')) || 0,
                    })
                  }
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
                {
                  id: '',
                  nombre: '',
                  tipoValidacion: 'CONFIRMACION',
                  segundosMinimos: 0,
                  estado: '',
                  iniciadoEn: -1,
                },
              ])
            }
          />
        </Seccion>
      </Pantalla>
    );
  }

  return (
    <Pantalla
      titulo="Rutina matutina"
      descripcion="Completa estos pasos cada mañana para desbloquear el resto del día."
      alRefrescar={cargar}
      pie={<Boton titulo="Editar rutina" variante="secundario" onPress={() => setEditando(true)} />}
    >
      <MensajeAviso mensaje={aviso} />
      <MensajeError mensaje={error} />
      <Seccion titulo={`Pasos (${pasos.filter(p => p.estado === 'COMPLETADO').length}/${pasos.length})`}>
        {pasos.length === 0 && <Texto tono="suave">Aún no tienes pasos. Agrégalos con «Editar rutina».</Texto>}
        {pasos.map(p => (
          <Tarjeta key={p.id}>
            <Texto>{p.nombre}</Texto>
            <Texto tono={p.estado === 'COMPLETADO' ? 'bien' : 'suave'}>
              {ESTADO_TEXTO[p.estado] ?? p.estado}
              {p.tipoValidacion === 'TEMPORIZADOR' ? ` · ${p.segundosMinimos} s` : ''}
            </Texto>
            {p.tipoValidacion === 'FOTO' && p.estado !== 'COMPLETADO' && (
              <>
                <Boton titulo={p.estado === 'PENDIENTE' ? 'Tomar foto' : 'Repetir foto'} onPress={() => tomarFoto(p.id)} />
                {bajaLuz === p.id && p.estado === 'PENDIENTE' && (
                  <>
                    <Campo etiqueta="Alternativa que completaste" value={alternativa} onChangeText={setAlternativa} />
                    <Boton titulo="Registrar alternativa" variante="secundario" onPress={() => registrarAlternativa(p.id)} />
                  </>
                )}
              </>
            )}
            {p.estado === 'PENDIENTE' &&
              p.tipoValidacion !== 'FOTO' &&
              (p.tipoValidacion === 'TEMPORIZADOR' && p.iniciadoEn < 0 ? (
                <Boton titulo="Iniciar" onPress={() => accion(() => GuardModule.iniciarPasoRutina(p.id))} />
              ) : (
                <Boton titulo="Completar" onPress={() => accion(() => GuardModule.completarPasoRutina(p.id, ''))} />
              ))}
          </Tarjeta>
        ))}
      </Seccion>
    </Pantalla>
  );
}
