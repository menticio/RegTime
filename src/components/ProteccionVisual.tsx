import React, {useCallback, useEffect, useState} from 'react';
import GuardModule, {type ProteccionVisualNativo} from '../native/NativeGuardModule';
import {mensajeDeError} from '../native/errors';
import {ALCANCE_STRIKE_TEXTO} from '../native/types';
import {formatoHora} from '../utils/hora';
import {Boton, Chip, Fila, MensajeError, Seccion, Tarjeta, Texto} from './ui';

const UMBRALES = [0.6, 0.7, 0.8, 0.9];

/**
 * CU-09: estado del escáner visual, umbral, métricas de captura/inferencia y strikes de hoy con el
 * reporte de falso positivo (FA-02: no revierte el strike).
 */
export function ProteccionVisual() {
  const [p, setP] = useState<ProteccionVisualNativo | null>(null);
  const [error, setError] = useState<string | null>(null);

  const cargar = useCallback(async () => {
    try {
      setP(await GuardModule.getProteccionVisual());
      setError(null);
    } catch (e) {
      setError(mensajeDeError(e));
    }
  }, []);

  useEffect(() => {
    cargar();
  }, [cargar]);

  const reportar = async (id: string) => {
    try {
      await GuardModule.reportarFalsoPositivo(id);
      await cargar();
    } catch (e) {
      setError(mensajeDeError(e));
    }
  };

  return (
    <Seccion titulo="Protección visual">
      <MensajeError mensaje={error} />
      {p && (
        <>
          <Tarjeta>
            <Texto tono={p.modeloInstalado ? 'bien' : 'aviso'}>
              {p.modeloInstalado ? '✓ Modelo instalado' : '✗ Sin modelo: copia explicito.tflite y explicito.json en assets/modelos'}
            </Texto>
            <Texto tono={p.capturaDisponible ? 'bien' : 'mal'}>
              {p.capturaDisponible ? '✓ Captura disponible' : '✗ Activa el servicio de accesibilidad'}
            </Texto>
            <Texto tono={p.appsRiesgo > 0 ? 'normal' : 'aviso'}>
              Apps de riesgo visual: {p.appsRiesgo}
              {p.appsRiesgo === 0 ? ' (márcalas en Apps)' : ''}
            </Texto>
            <Texto tono="suave">Umbral del modelo (más alto = menos detecciones):</Texto>
            <Fila>
              {UMBRALES.map(u => (
                <Chip
                  key={u}
                  texto={u.toFixed(1)}
                  activo={Math.abs(p.umbral - u) < 0.01}
                  onPress={() => {
                    GuardModule.setUmbralVisual(u);
                    setP({...p, umbral: u});
                  }}
                />
              ))}
            </Fila>
            <Texto tono="suave">
              Capturas {p.capturas} · fallidas {p.fallidas} · sin cambio {p.sinCambio} · inferencias {p.inferencias} (
              {p.msInferenciaPromedio} ms) · en ahorro {p.enAhorro}
            </Texto>
          </Tarjeta>
          {p.strikesHoy.length === 0 ? (
            <Texto tono="suave">Sin strikes hoy.</Texto>
          ) : (
            p.strikesHoy.map(s => (
              <Tarjeta key={s.id}>
                <Texto tono={s.alcance ? 'mal' : 'aviso'}>
                  Strike {s.numero}/3 (ciclo {s.ciclo}) · {ALCANCE_STRIKE_TEXTO[s.alcance] ?? s.alcance}
                </Texto>
                <Texto tono="suave">
                  {formatoHora(s.ocurridoEn)} · {s.packageName} · puntuación {s.puntuacion.toFixed(2)}
                  {s.bloqueadoHasta > 0 ? ` · hasta ${formatoHora(s.bloqueadoHasta)}` : ''}
                </Texto>
                {s.falsoPositivo ? (
                  <Texto tono="suave">Reportado como falso positivo (el strike se mantiene)</Texto>
                ) : (
                  <Boton titulo="Reportar falso positivo" variante="secundario" onPress={() => reportar(s.id)} />
                )}
              </Tarjeta>
            ))
          )}
          <Boton titulo="Refrescar" variante="secundario" onPress={cargar} />
        </>
      )}
    </Seccion>
  );
}
