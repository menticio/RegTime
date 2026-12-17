import React, {useCallback, useEffect, useState} from 'react';
import {PermissionsAndroid} from 'react-native';
import {
  Boton,
  Campo,
  Chip,
  Datos,
  Etiqueta,
  Fila,
  MensajeError,
  Pantalla,
  Seccion,
  Separador,
  Tarjeta,
  Texto,
  Titulo,
} from '../components/ui';
import GuardModule, {type ProgresoRetosNativo, type ResultadoRetoNativo, type RetoNativo} from '../native/NativeGuardModule';
import {mensajeDeError} from '../native/errors';
import {MODALIDAD_TEXTO, MOTIVO_TEXTO, type ModalidadReto} from '../native/types';
import {formatoHora} from '../utils/hora';

/**
 * CU-08. Kotlin elige el término, evalúa la respuesta y crea la concesión (RN-10): aquí solo se
 * presenta. paquete '' = práctica (acertar no desbloquea nada).
 */
export default function RetoInglesScreen({paquete}: {paquete: string}) {
  const [reto, setReto] = useState<RetoNativo | null>(null);
  const [respuesta, setRespuesta] = useState('');
  const [aviso, setAviso] = useState<string | null>(null);
  const [exito, setExito] = useState<ResultadoRetoNativo | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [vozDisponible, setVozDisponible] = useState(false);
  const [ocupado, setOcupado] = useState(false);
  const [progreso, setProgreso] = useState<ProgresoRetosNativo | null>(null);

  const cargarProgreso = useCallback(() => {
    GuardModule.getProgresoRetos().then(setProgreso, () => setProgreso(null));
  }, []);

  /** modalidad '' = la preferida del término; cambiar solo la modalidad conserva el término. */
  const pedir = useCallback(
    async (modalidad: string = '') => {
      try {
        setReto(await GuardModule.solicitarReto(paquete, modalidad));
        setRespuesta('');
        setExito(null);
        setError(null);
      } catch (e) {
        setError(mensajeDeError(e));
      }
    },
    [paquete],
  );

  useEffect(() => {
    setAviso(null);
    pedir();
    cargarProgreso();
    GuardModule.getVozDisponible().then(setVozDisponible, () => setVozDisponible(false));
  }, [pedir, cargarProgreso]);

  const responder = async (texto: string) => {
    if (!reto || ocupado) {
      return;
    }
    setOcupado(true);
    try {
      const r = await GuardModule.responderReto(reto.retoId, texto, reto.modalidad);
      setError(null);
      setRespuesta('');
      if (r.aprobado) {
        setExito(r);
        setAviso(null);
        setReto(null);
      } else if (r.siguiente) {
        // FA-02: tras el segundo fallo, la respuesta y un reto nuevo en selección.
        setAviso(`La respuesta era «${r.correcta}». Prueba con este:`);
        setReto(r.siguiente);
      } else {
        setAviso(`No es correcto. ${r.pista}`);
        setReto({...reto, intento: 2, pista: r.pista});
      }
      cargarProgreso();
    } catch (e) {
      setError(mensajeDeError(e));
    } finally {
      setOcupado(false);
    }
  };

  const hablar = async () => {
    const permiso = await PermissionsAndroid.request(PermissionsAndroid.PERMISSIONS.RECORD_AUDIO);
    if (permiso !== PermissionsAndroid.RESULTS.GRANTED) {
      setError('Permite el micrófono para responder por voz, o cambia de modalidad.');
      return;
    }
    let alternativas: string[] = [];
    setOcupado(true);
    try {
      alternativas = await GuardModule.escucharIngles();
      setRespuesta(alternativas[0] ?? '');
    } catch (e) {
      setError(mensajeDeError(e));
    } finally {
      setOcupado(false);
    }
    if (alternativas.length > 0) {
      await responder(alternativas.join('\n'));
    }
  };

  const modalidades: ModalidadReto[] = vozDisponible ? ['SELECCION', 'ESCRITURA', 'VOZ'] : ['SELECCION', 'ESCRITURA'];

  return (
    <Pantalla
      titulo="Inglés"
      descripcion={
        paquete
          ? 'Acierta para habilitar el ocio durante el tiempo de concesión de tu perfil.'
          : 'Práctica: acertar mejora tu repaso pero no desbloquea apps.'
      }
      extra={
        reto ? (
          <Fila>
            {modalidades.map(m => (
              <Chip key={m} texto={MODALIDAD_TEXTO[m]} activo={reto.modalidad === m} onPress={() => reto.modalidad !== m && pedir(m)} />
            ))}
          </Fila>
        ) : undefined
      }
      pie={reto && reto.intento === 1 ? <Boton titulo="Otro término" variante="secundario" onPress={() => pedir()} /> : undefined}
    >
      <MensajeError mensaje={error} />

      {exito && (
        <Tarjeta>
          <Texto tono="bien">¡Correcto!</Texto>
          {exito.concesionHastaMs > 0 && (
            <>
              <Texto>Ocio habilitado hasta las {formatoHora(exito.concesionHastaMs)}</Texto>
              {paquete !== '' && <Boton titulo="Abrir la app" onPress={() => GuardModule.abrirApp(paquete)} />}
            </>
          )}
          {exito.sinConcesion !== '' && <Texto tono="aviso">Sin concesión: {MOTIVO_TEXTO[exito.sinConcesion] ?? exito.sinConcesion}</Texto>}
          <Boton titulo="Otro reto" variante="secundario" onPress={() => pedir()} />
        </Tarjeta>
      )}

      {reto && (
        <>
          <Tarjeta destacada>
            <Texto tono="suave">¿Cómo se dice en inglés?</Texto>
            <Titulo>{reto.significado}</Titulo>
            {reto.ejemplo !== '' && <Texto tono="suave">«{reto.ejemplo}»</Texto>}
            {aviso && <Texto tono="aviso">{aviso}</Texto>}

            {reto.modalidad === 'SELECCION' &&
              reto.opciones.map(o => (
                <Boton key={o} titulo={o} variante="secundario" deshabilitado={ocupado} onPress={() => responder(o)} />
              ))}

            {reto.modalidad === 'ESCRITURA' && (
              <>
                <Campo
                  etiqueta="Tu respuesta"
                  value={respuesta}
                  onChangeText={setRespuesta}
                  autoCapitalize="none"
                  autoCorrect={false}
                  onSubmitEditing={() => respuesta.trim() && responder(respuesta)}
                />
                <Boton titulo="Responder" deshabilitado={ocupado || !respuesta.trim()} onPress={() => responder(respuesta)} />
              </>
            )}

            {reto.modalidad === 'VOZ' && (
              <>
                <Boton titulo={ocupado ? 'Escuchando…' : 'Hablar'} deshabilitado={ocupado} onPress={hablar} />
                {respuesta !== '' && <Texto tono="suave">Entendí: «{respuesta}»</Texto>}
              </>
            )}
          </Tarjeta>
        </>
      )}

      {progreso && (
        <Seccion titulo="Tu repaso">
          <Datos
            datos={[
              {
                valor: String(progreso.aciertosHoy),
                etiqueta: 'Aciertos hoy',
                tono: progreso.aciertosHoy > 0 ? 'bien' : 'normal',
              },
              {
                valor: String(progreso.total),
                etiqueta: 'Términos en el banco',
              },
            ]}
          />
          <Separador />
          <Texto tono="suave">Repaso espaciado: la caja 1 son términos nuevos y la 5, los que ya dominas.</Texto>
          <Fila>
            {progreso.porCaja.map((n, i) => (
              <Etiqueta key={i} texto={`Caja ${i + 1}: ${n}`} />
            ))}
          </Fila>
        </Seccion>
      )}
    </Pantalla>
  );
}
