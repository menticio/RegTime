import {useCallback, useEffect, useState} from 'react';
import {AppState} from 'react-native';
import GuardModule, {type EstadoDiaNativo} from './NativeGuardModule';
import {mensajeDeError} from './errors';

/**
 * Kotlin es la fuente de verdad: el estado se pide al montar, al volver a primer plano y cuando
 * la pantalla lo solicita tras una acción. Los eventos nativos (fases posteriores) solo invalidan.
 */
export function useEstadoDia() {
  const [estado, setEstado] = useState<EstadoDiaNativo | null>(null);
  const [error, setError] = useState<string | null>(null);

  const refrescar = useCallback(async () => {
    try {
      setEstado(await GuardModule.getEstadoDia());
      setError(null);
    } catch (e) {
      setError(mensajeDeError(e));
    }
  }, []);

  useEffect(() => {
    refrescar();
    const sub = AppState.addEventListener('change', s => {
      if (s === 'active') {
        refrescar();
      }
    });
    return () => sub.remove();
  }, [refrescar]);

  return {estado, error, refrescar};
}
