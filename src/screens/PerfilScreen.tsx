import React, {useCallback, useEffect, useState} from 'react';
import {Ajuste, Boton, Campo, Chip, Fila, MensajeError, MensajeOk, Pantalla, Seccion, Separador, Texto} from '../components/ui';
import GuardModule, {type PerfilNativo} from '../native/NativeGuardModule';
import {mensajeDeError} from '../native/errors';
import {RIGOR_TEXTO} from '../native/types';
import {diasDesdeMascara, LETRAS_DIAS, mascaraDesdeDias, normalizarHora} from '../utils/hora';

const CAMPOS_HORA: {clave: keyof PerfilNativo; etiqueta: string}[] = [
  {clave: 'horaDespertar', etiqueta: 'Despertar'},
  {clave: 'horaLimiteNoche', etiqueta: 'Límite nocturno (máx. 23:00)'},
  {clave: 'jornadaInicio', etiqueta: 'Jornada inicio'},
  {clave: 'jornadaFin', etiqueta: 'Jornada fin'},
  {clave: 'ventanaOcioInicio', etiqueta: 'Ocio desde'},
  {clave: 'ventanaOcioFin', etiqueta: 'Ocio hasta'},
];

const CAMPOS_NUMERO: {clave: keyof PerfilNativo; etiqueta: string}[] = [
  {clave: 'minTareas', etiqueta: 'Mín. tareas'},
  {clave: 'maxTareas', etiqueta: 'Máx. tareas'},
  {clave: 'duracionConcesionMin', etiqueta: 'Concesión de ocio (min)'},
  {
    clave: 'intervaloRecordatorioMin',
    etiqueta: 'Intervalo entre recordatorios (min)',
  },
  {
    clave: 'enfriamientoMinStrike3',
    etiqueta: 'Enfriamiento strike 3 (20–40 min)',
  },
];

export default function PerfilScreen() {
  const [perfiles, setPerfiles] = useState<PerfilNativo[]>([]);
  const [actual, setActual] = useState<PerfilNativo | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [ok, setOk] = useState(false);
  const [forzadoHoy, setForzadoHoy] = useState('');

  const cargar = useCallback(async () => {
    try {
      const lista = await GuardModule.listarPerfiles();
      setPerfiles(lista);
      setActual(prev => lista.find(p => p.id === prev?.id) ?? lista[0] ?? null);
      setForzadoHoy(await GuardModule.getPerfilForzadoHoy());
    } catch (e) {
      setError(mensajeDeError(e));
    }
  }, []);

  useEffect(() => {
    cargar();
  }, [cargar]);

  if (!actual) {
    return (
      <Pantalla titulo="Perfil">
        <MensajeError mensaje={error} />
      </Pantalla>
    );
  }

  const set = (cambio: Partial<PerfilNativo>) => {
    setOk(false);
    setActual({...actual, ...cambio});
  };
  const dias = diasDesdeMascara(actual.diasSemana);

  const guardar = async () => {
    const normalizado = {...actual};
    for (const {clave, etiqueta} of CAMPOS_HORA) {
      const h = normalizarHora(String(actual[clave]));
      if (h === null) {
        setError(`${etiqueta}: usa HH:MM`);
        return;
      }
      (normalizado as Record<string, unknown>)[clave] = h;
    }
    try {
      setActual(await GuardModule.guardarPerfil(normalizado));
      setError(null);
      setOk(true);
      cargar();
    } catch (e) {
      setError(mensajeDeError(e));
    }
  };

  const forzar = async (perfilId: string) => {
    try {
      await GuardModule.forzarPerfilHoy(perfilId, perfilId ? 'Elegido manualmente' : '');
      setError(null);
      setForzadoHoy(perfilId);
    } catch (e) {
      setError(mensajeDeError(e));
    }
  };

  const nuevoPerfil = () =>
    setActual({
      ...actual,
      id: '',
      nombre: 'Nuevo perfil',
      diasSemana: 0,
      esPredeterminado: false,
    });

  return (
    <Pantalla
      titulo="Perfil"
      descripcion="Cada perfil define en qué días aplica, su horario y las reglas del ocio. Elige uno para editarlo."
      extra={
        <Fila>
          {perfiles.map(p => (
            <Chip key={p.id} texto={p.nombre} activo={p.id === actual.id} onPress={() => setActual(p)} />
          ))}
          <Chip texto="+ Nuevo perfil" activo={actual.id === ''} onPress={nuevoPerfil} />
        </Fila>
      }
      pie={<Boton titulo={actual.id === '' ? 'Crear perfil' : 'Guardar perfil'} onPress={guardar} />}
    >
      <MensajeError mensaje={error} />
      <MensajeOk mensaje={ok && 'Perfil guardado'} />
      <Seccion titulo="General">
        <Campo etiqueta="Nombre" value={actual.nombre} onChangeText={v => set({nombre: v})} />
        <Texto tono="suave">Días en que aplica</Texto>
        <Fila>
          {LETRAS_DIAS.map((l, i) => (
            <Chip
              key={l}
              texto={l}
              activo={dias[i]}
              onPress={() =>
                set({
                  diasSemana: mascaraDesdeDias(dias.map((d, j) => (j === i ? !d : d))),
                })
              }
            />
          ))}
        </Fila>
        <Separador />
        <Ajuste texto="Perfil predeterminado" value={actual.esPredeterminado} onValueChange={v => set({esPredeterminado: v})} />
      </Seccion>
      <Seccion titulo="Horario">
        <Texto tono="suave">Formato HH:MM. Deja vacío lo que no aplique.</Texto>
        <Separador />
        {CAMPOS_HORA.map(({clave, etiqueta}) => (
          <Campo key={clave} etiqueta={etiqueta} value={String(actual[clave])} onChangeText={v => set({[clave]: v})} />
        ))}
      </Seccion>
      <Seccion titulo="Focus Timer">
        <Texto tono="suave">Al abrir una app no permitida durante una sesión de foco:</Texto>
        <Fila>
          {Object.keys(RIGOR_TEXTO).map(r => (
            <Chip key={r} texto={RIGOR_TEXTO[r]} activo={actual.rigorFocus === r} onPress={() => set({rigorFocus: r})} />
          ))}
        </Fila>
        <Texto tono="suave">
          {actual.rigorFocus === 'REINICIAR' ? 'El tiempo acumulado vuelve a cero.' : 'Se pausa y conserva el tiempo acumulado.'} En modo
          estricto siempre se reinicia.
        </Texto>
      </Seccion>
      <Seccion titulo="Reto de inglés">
        <Texto tono="suave">Cuando el ocio está disponible, antes de abrir una app de ocio:</Texto>
        <Fila>
          <Chip texto="Pedir reto" activo={actual.retosInglesHabilitados} onPress={() => set({retosInglesHabilitados: true})} />
          <Chip texto="Abrir directo" activo={!actual.retosInglesHabilitados} onPress={() => set({retosInglesHabilitados: false})} />
        </Fila>
        <Texto tono="suave">Acertar habilita el ocio durante la concesión de abajo.</Texto>
      </Seccion>
      <Seccion titulo="Reglas">
        {CAMPOS_NUMERO.map(({clave, etiqueta}) => (
          <Campo
            key={clave}
            etiqueta={etiqueta}
            keyboardType="number-pad"
            value={String(actual[clave])}
            onChangeText={v => set({[clave]: Number(v.replace(/\D/g, '')) || 0})}
          />
        ))}
      </Seccion>
      {actual.id !== '' && (
        <Seccion titulo="Solo por hoy">
          {forzadoHoy === actual.id ? (
            <>
              <Texto tono="bien">Este perfil está forzado para el día lógico actual.</Texto>
              <Boton titulo="Volver al perfil del calendario" variante="secundario" onPress={() => forzar('')} />
            </>
          ) : (
            <Boton titulo="Usar este perfil hoy" variante="secundario" onPress={() => forzar(actual.id)} />
          )}
          <Texto tono="suave">El cambio caduca solo al terminar el día lógico.</Texto>
        </Seccion>
      )}
    </Pantalla>
  );
}
