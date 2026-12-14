import React, {useCallback, useEffect, useState} from 'react';
import {ScrollView, Switch} from 'react-native';
import {Boton, Campo, Chip, Fila, MensajeError, Seccion, Texto, Titulo} from '../components/ui';
import GuardModule, {type PerfilNativo} from '../native/NativeGuardModule';
import {mensajeDeError} from '../native/errors';
import {diasDesdeMascara, LETRAS_DIAS, mascaraDesdeDias, normalizarHora} from '../utils/hora';
import {estilosPantalla} from './estilos';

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
  {clave: 'enfriamientoMinStrike3', etiqueta: 'Enfriamiento strike 3 (20–40 min)'},
];

export default function PerfilScreen() {
  const [perfiles, setPerfiles] = useState<PerfilNativo[]>([]);
  const [actual, setActual] = useState<PerfilNativo | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [ok, setOk] = useState(false);

  const cargar = useCallback(async () => {
    try {
      const lista = await GuardModule.listarPerfiles();
      setPerfiles(lista);
      setActual(prev => lista.find(p => p.id === prev?.id) ?? lista[0] ?? null);
    } catch (e) {
      setError(mensajeDeError(e));
    }
  }, []);

  useEffect(() => {
    cargar();
  }, [cargar]);

  if (!actual) {
    return (
      <ScrollView contentContainerStyle={estilosPantalla.contenido}>
        <Titulo>Perfil</Titulo>
        <MensajeError mensaje={error} />
      </ScrollView>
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

  const nuevoPerfil = () =>
    setActual({...actual, id: '', nombre: 'Nuevo perfil', diasSemana: 0, esPredeterminado: false});

  return (
    <ScrollView contentContainerStyle={estilosPantalla.contenido}>
      <Titulo>Perfil horario</Titulo>
      <Fila>
        {perfiles.map(p => (
          <Chip key={p.id} texto={p.nombre} activo={p.id === actual.id} onPress={() => setActual(p)} />
        ))}
        <Chip texto="+ Nuevo" activo={actual.id === ''} onPress={nuevoPerfil} />
      </Fila>
      <Seccion titulo="General">
        <Campo etiqueta="Nombre" value={actual.nombre} onChangeText={v => set({nombre: v})} />
        <Texto tono="suave">Días en que aplica</Texto>
        <Fila>
          {LETRAS_DIAS.map((l, i) => (
            <Chip
              key={l}
              texto={l}
              activo={dias[i]}
              onPress={() => set({diasSemana: mascaraDesdeDias(dias.map((d, j) => (j === i ? !d : d)))})}
            />
          ))}
        </Fila>
        <Fila>
          <Texto tono="suave">Predeterminado</Texto>
          <Switch value={actual.esPredeterminado} onValueChange={v => set({esPredeterminado: v})} />
        </Fila>
      </Seccion>
      <Seccion titulo="Horario (HH:MM, vacío = sin valor)">
        {CAMPOS_HORA.map(({clave, etiqueta}) => (
          <Campo key={clave} etiqueta={etiqueta} value={String(actual[clave])} onChangeText={v => set({[clave]: v})} />
        ))}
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
      <MensajeError mensaje={error} />
      {ok && <Texto tono="bien">Perfil guardado</Texto>}
      <Boton titulo="Guardar perfil" onPress={guardar} />
    </ScrollView>
  );
}
