import React, {useCallback, useEffect, useState} from 'react';
import {Boton, Campo, Chip, Fila, MensajeAviso, MensajeError, Pantalla, Seccion, Tarjeta, Texto} from '../components/ui';
import GuardModule, {type ContextoNativo, type ZonaNativa} from '../native/NativeGuardModule';
import {mensajeDeError} from '../native/errors';
import {CONTEXTO_TEXTO, FUENTE_TEXTO, TIPO_ZONA_TEXTO, type TipoZona} from '../native/types';

/** Borrador editable: números como texto para no pelear con el teclado. */
type Borrador = {
  id: string;
  nombre: string;
  tipo: TipoZona;
  latitud: string;
  longitud: string;
  radio: string;
  ssids: string[];
  nuevaRed: string;
};

const vacio = (): Borrador => ({
  id: '',
  nombre: '',
  tipo: 'CASA',
  latitud: '',
  longitud: '',
  radio: '150',
  ssids: [],
  nuevaRed: '',
});

const desde = (z: ZonaNativa): Borrador => ({
  id: z.id,
  nombre: z.nombre,
  tipo: z.tipo as TipoZona,
  latitud: z.tieneCoordenadas ? String(z.latitud) : '',
  longitud: z.tieneCoordenadas ? String(z.longitud) : '',
  radio: String(z.radioMetros),
  ssids: z.ssids,
  nuevaRed: '',
});

/** Convierte el borrador al contrato; solo formato, las reglas las valida Kotlin. */
export function aZonaNativa(b: Borrador): ZonaNativa | string {
  const conCoordenadas = b.latitud.trim() !== '' || b.longitud.trim() !== '';
  const lat = Number(b.latitud.replace(',', '.'));
  const lon = Number(b.longitud.replace(',', '.'));
  if (conCoordenadas && (!Number.isFinite(lat) || !Number.isFinite(lon) || b.latitud.trim() === '' || b.longitud.trim() === '')) {
    return 'Latitud y longitud deben ser números (ej. 4.6097 y -74.0817)';
  }
  return {
    id: b.id,
    nombre: b.nombre,
    tipo: b.tipo,
    tieneCoordenadas: conCoordenadas,
    latitud: conCoordenadas ? lat : 0,
    longitud: conCoordenadas ? lon : 0,
    radioMetros: Number(b.radio) || 0,
    ssids: b.ssids,
  };
}

/** RF-03: zonas CASA / EMPRESA con redes Wi-Fi (señal principal) y geocerca (secundaria). */
export default function ZonasScreen() {
  const [zonas, setZonas] = useState<ZonaNativa[]>([]);
  const [contexto, setContexto] = useState<ContextoNativo | null>(null);
  const [actual, setActual] = useState<Borrador | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [aviso, setAviso] = useState<string | null>(null);
  const [leyendo, setLeyendo] = useState(false);

  const cargar = useCallback(async () => {
    try {
      const [z, c] = await Promise.all([GuardModule.listarZonas(), GuardModule.getContexto()]);
      setZonas(z);
      setContexto(c);
    } catch (e) {
      setError(mensajeDeError(e));
    }
  }, []);

  useEffect(() => {
    cargar();
  }, [cargar]);

  const set = (cambio: Partial<Borrador>) => actual && setActual({...actual, ...cambio});

  const usarLecturaActual = async (que: 'red' | 'ubicacion') => {
    if (!actual) {
      return;
    }
    setLeyendo(true);
    try {
      const l = await GuardModule.getLecturaActual();
      if (que === 'red') {
        if (!l.ssid) {
          setAviso('No hay red Wi-Fi legible: conéctate y concede el permiso de ubicación.');
        } else if (!actual.ssids.includes(l.ssid)) {
          set({ssids: [...actual.ssids, l.ssid]});
        }
      } else if (!l.tieneUbicacion) {
        setAviso('No se obtuvo ubicación en 15 s. Inténtalo al aire libre.');
      } else if (l.simulada) {
        setAviso('La ubicación es simulada: no se usa.');
      } else {
        set({latitud: l.latitud.toFixed(6), longitud: l.longitud.toFixed(6)});
        setAviso(`Ubicación tomada (precisión ${Math.round(l.precisionM)} m).`);
      }
    } catch (e) {
      setError(mensajeDeError(e));
    } finally {
      setLeyendo(false);
    }
  };

  const guardar = async () => {
    if (!actual) {
      return;
    }
    const zona = aZonaNativa(actual);
    if (typeof zona === 'string') {
      setError(zona);
      return;
    }
    try {
      await GuardModule.guardarZona(zona);
      setError(null);
      setAviso('Zona guardada');
      setActual(null);
      cargar();
    } catch (e) {
      setError(mensajeDeError(e));
    }
  };

  const eliminar = async (id: string) => {
    try {
      await GuardModule.eliminarZona(id);
      setActual(null);
      cargar();
    } catch (e) {
      setError(mensajeDeError(e));
    }
  };

  return (
    <Pantalla
      titulo={actual ? (actual.id ? 'Editar zona' : 'Nueva zona') : 'Zonas'}
      descripcion={
        actual
          ? 'La red Wi-Fi es la señal principal; la geocerca es un respaldo opcional.'
          : 'Lugares que cambian las reglas: en la empresa el ocio queda bloqueado.'
      }
      alRefrescar={actual ? undefined : cargar}
      pie={
        actual ? (
          [
            <Boton key="cancelar" titulo="Cancelar" variante="secundario" onPress={() => setActual(null)} />,
            <Boton key="guardar" titulo="Guardar zona" onPress={guardar} />,
          ]
        ) : (
          <Boton titulo="+ Nueva zona" onPress={() => setActual(vacio())} />
        )
      }
    >
      {contexto && !actual && (
        <Tarjeta destacada>
          <Texto>{CONTEXTO_TEXTO[contexto.contexto] ?? contexto.contexto}</Texto>
          <Texto tono="suave">
            {FUENTE_TEXTO[contexto.fuente] ?? contexto.fuente}
            {contexto.ssid ? ` · red ${contexto.ssid}` : ''}
          </Texto>
          {contexto.contexto === 'EMPRESA' && <Texto tono="aviso">En la empresa el ocio está bloqueado.</Texto>}
        </Tarjeta>
      )}
      <MensajeError mensaje={error} />
      <MensajeAviso mensaje={aviso} />

      {actual ? (
        <>
          <Seccion titulo="Datos">
            <Campo etiqueta="Nombre" value={actual.nombre} onChangeText={v => set({nombre: v})} />
            <Fila>
              {(Object.keys(TIPO_ZONA_TEXTO) as TipoZona[]).map(t => (
                <Chip key={t} texto={TIPO_ZONA_TEXTO[t]} activo={actual.tipo === t} onPress={() => set({tipo: t})} />
              ))}
            </Fila>
          </Seccion>

          <Seccion titulo="Redes Wi-Fi">
            {actual.ssids.length === 0 && <Texto tono="suave">Sin redes todavía.</Texto>}
            <Fila>
              {actual.ssids.map(r => (
                <Chip key={r} texto={`${r} ✕`} activo onPress={() => set({ssids: actual.ssids.filter(x => x !== r)})} />
              ))}
            </Fila>
            <Fila>
              <Campo etiqueta="Agregar red por nombre" value={actual.nuevaRed} onChangeText={v => set({nuevaRed: v})} />
            </Fila>
            <Fila>
              <Boton
                titulo="Agregar"
                variante="secundario"
                deshabilitado={actual.nuevaRed.trim() === ''}
                onPress={() =>
                  set({
                    ssids: [...new Set([...actual.ssids, actual.nuevaRed.trim()])],
                    nuevaRed: '',
                  })
                }
              />
              <Boton titulo="Usar la red actual" variante="secundario" deshabilitado={leyendo} onPress={() => usarLecturaActual('red')} />
            </Fila>
          </Seccion>

          <Seccion titulo="Geocerca (opcional)">
            <Texto tono="suave">Necesita la ubicación todo el tiempo (Permisos).</Texto>
            <Fila>
              <Campo
                etiqueta="Latitud"
                keyboardType="numbers-and-punctuation"
                value={actual.latitud}
                onChangeText={v => set({latitud: v})}
              />
              <Campo
                etiqueta="Longitud"
                keyboardType="numbers-and-punctuation"
                value={actual.longitud}
                onChangeText={v => set({longitud: v})}
              />
            </Fila>
            <Campo
              etiqueta="Radio (100–5000 m)"
              keyboardType="number-pad"
              value={actual.radio}
              onChangeText={v => set({radio: v.replace(/\D/g, '')})}
            />
            <Boton
              titulo={leyendo ? 'Leyendo ubicación…' : 'Usar mi ubicación actual'}
              variante="secundario"
              deshabilitado={leyendo}
              onPress={() => usarLecturaActual('ubicacion')}
            />
          </Seccion>

          {actual.id !== '' && (
            <Seccion titulo="Eliminar">
              <Texto tono="suave">Las reglas dejarán de usar esta zona.</Texto>
              <Boton titulo="Eliminar zona" variante="secundario" onPress={() => eliminar(actual.id)} />
            </Seccion>
          )}
        </>
      ) : (
        <Seccion titulo="Tus zonas">
          {zonas.length === 0 && (
            <Texto tono="suave">Sin zonas: el contexto siempre será desconocido y no se aplica el bloqueo en la empresa.</Texto>
          )}
          {zonas.map(z => (
            <Tarjeta key={z.id}>
              <Texto>
                {z.nombre} · {TIPO_ZONA_TEXTO[z.tipo as TipoZona] ?? z.tipo}
              </Texto>
              <Texto tono="suave">
                {z.ssids.length > 0 ? `Wi-Fi: ${z.ssids.join(', ')}` : 'Sin redes'}
                {z.tieneCoordenadas ? ` · geocerca ${z.radioMetros} m` : ''}
              </Texto>
              <Boton titulo="Editar" variante="secundario" onPress={() => setActual(desde(z))} />
            </Tarjeta>
          ))}
        </Seccion>
      )}
    </Pantalla>
  );
}
