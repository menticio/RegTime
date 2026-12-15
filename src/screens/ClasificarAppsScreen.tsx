import React, {useCallback, useEffect, useMemo, useState} from 'react';
import {FlatList, View} from 'react-native';
import {Campo, Chip, Fila, MensajeError, Tarjeta, Texto, Titulo} from '../components/ui';
import GuardModule, {type AppInstalada} from '../native/NativeGuardModule';
import {mensajeDeError} from '../native/errors';
import {CATEGORIA_APP_TEXTO, type CategoriaApp} from '../native/types';
import {estilosPantalla} from './estilos';

const CATEGORIAS = Object.keys(CATEGORIA_APP_TEXTO) as CategoriaApp[];

export default function ClasificarAppsScreen() {
  const [apps, setApps] = useState<AppInstalada[]>([]);
  const [filtro, setFiltro] = useState('');
  const [error, setError] = useState<string | null>(null);

  const cargar = useCallback(async () => {
    try {
      setApps(await GuardModule.listarAppsInstaladas());
    } catch (e) {
      setError(mensajeDeError(e));
    }
  }, []);

  useEffect(() => {
    cargar();
  }, [cargar]);

  const clasificar = async (app: AppInstalada, categoria: CategoriaApp) => {
    setApps(prev => prev.map(a => (a.packageName === app.packageName ? {...a, categoria} : a)));
    try {
      await GuardModule.clasificarApps([{packageName: app.packageName, label: app.label, categoria}]);
      setError(null);
    } catch (e) {
      setError(mensajeDeError(e));
      cargar();
    }
  };

  /** CU-09: solo las apps de riesgo visual se escanean. */
  const marcarRiesgo = async (app: AppInstalada) => {
    const riesgo = !app.esRiesgoVisual;
    setApps(prev => prev.map(a => (a.packageName === app.packageName ? {...a, esRiesgoVisual: riesgo} : a)));
    try {
      await GuardModule.marcarRiesgoVisual(app.packageName, app.label, riesgo);
      setError(null);
    } catch (e) {
      setError(mensajeDeError(e));
      cargar();
    }
  };

  const visibles = useMemo(() => {
    const f = filtro.trim().toLowerCase();
    return f ? apps.filter(a => a.label.toLowerCase().includes(f) || a.packageName.includes(f)) : apps;
  }, [apps, filtro]);

  return (
    <View style={estilosPantalla.contenido}>
      <Titulo>Clasificar apps</Titulo>
      <Texto tono="suave">
        Las apps de «Ocio» quedan bajo las reglas del día. Sin clasificar = Neutra. «Riesgo visual» = la protección visual escanea
        su pantalla.
      </Texto>
      <Campo etiqueta="Buscar" value={filtro} onChangeText={setFiltro} />
      <MensajeError mensaje={error} />
      <FlatList
        data={visibles}
        keyExtractor={a => a.packageName}
        renderItem={({item}) => (
          <Tarjeta>
            <Texto>{item.label}</Texto>
            <Texto tono="suave">{item.packageName}</Texto>
            <Fila>
              {CATEGORIAS.map(c => (
                <Chip key={c} texto={CATEGORIA_APP_TEXTO[c]} activo={item.categoria === c} onPress={() => clasificar(item, c)} />
              ))}
            </Fila>
            <Chip texto="Riesgo visual" activo={item.esRiesgoVisual} onPress={() => marcarRiesgo(item)} />
          </Tarjeta>
        )}
      />
    </View>
  );
}
