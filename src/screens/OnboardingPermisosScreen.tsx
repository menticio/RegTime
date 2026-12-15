/**
 * Onboarding de permisos (CU-12), protección visual (CU-09) y diagnóstico del spike de la Fase 0.
 */
import React, {useCallback, useEffect, useMemo, useState} from 'react';
import {AppState, PermissionsAndroid, Platform, ScrollView} from 'react-native';
import {ProteccionVisual} from '../components/ProteccionVisual';
import {Boton, MensajeError, Seccion, Tarjeta, Texto, Titulo} from '../components/ui';
import GuardModule, {type Permisos, type SpikeLogEntry} from '../native/NativeGuardModule';
import {mensajeDeError} from '../native/errors';
import {computeLatencyStats, LATENCY_TARGET_MS} from '../spike/latencyStats';
import {estilosPantalla} from './estilos';

const LOG_LIMIT = 200;

function fechaHora(epochMs: number): string {
  return epochMs ? new Date(epochMs).toLocaleString() : '—';
}

function Estado({ok, texto}: {ok: boolean; texto: string}) {
  return <Texto tono={ok ? 'bien' : 'mal'}>{`${ok ? '✓' : '✗'} ${texto}`}</Texto>;
}

export default function OnboardingPermisosScreen() {
  const [permisos, setPermisos] = useState<Permisos | null>(null);
  const [log, setLog] = useState<SpikeLogEntry[]>([]);
  const [error, setError] = useState<string | null>(null);

  const refrescar = useCallback(async () => {
    try {
      const [p, l] = await Promise.all([GuardModule.getPermisos(), GuardModule.getSpikeLog(LOG_LIMIT)]);
      setPermisos(p);
      setLog(l);
      setError(null);
    } catch (e) {
      setError(mensajeDeError(e));
    }
  }, []);

  useEffect(() => {
    refrescar();
    const sub = AppState.addEventListener('change', s => s === 'active' && refrescar());
    return () => sub.remove();
  }, [refrescar]);

  const stats = useMemo(
    () => computeLatencyStats(log.filter(e => e.type === 'BLOCK').map(e => e.latencyMs)),
    [log],
  );
  const ciclo = log.filter(e => e.type !== 'BLOCK').slice(0, 15);

  return (
    <ScrollView contentContainerStyle={estilosPantalla.contenido}>
      <Titulo>Permisos y diagnóstico</Titulo>
      <Texto tono="suave">Puente nativo: {GuardModule.ping()}</Texto>
      <MensajeError mensaje={error} />

      <Seccion titulo="Permisos">
        {permisos && (
          <Tarjeta>
            <Texto tono="suave">
              {permisos.manufacturer} {permisos.model} · API {permisos.sdkInt}
            </Texto>
            <Estado ok={permisos.accessibilityEnabled} texto="Servicio de accesibilidad habilitado" />
            <Estado ok={permisos.serviceConnected} texto={`Servicio conectado (${fechaHora(permisos.serviceConnectedAt)})`} />
            <Estado ok={permisos.ignoringBatteryOptimizations} texto="Sin optimización de batería" />
            <Estado ok={permisos.notificationsEnabled} texto="Notificaciones permitidas" />
            <Estado ok={permisos.ubicacionPrecisa} texto="Ubicación precisa (red Wi-Fi y tareas de ubicación)" />
            <Estado ok={permisos.ubicacionSegundoPlano} texto="Ubicación todo el tiempo (contexto y geocercas)" />
            <Estado ok={permisos.estadisticasUso} texto="Estadísticas de uso (minutos de ocio en Métricas)" />
          </Tarjeta>
        )}
        <Boton titulo="1. Info de la app (⋮ → Permitir ajustes restringidos)" variante="secundario" onPress={() => GuardModule.openAppDetailsSettings()} />
        <Boton titulo="2. Activar servicio de accesibilidad" variante="secundario" onPress={() => GuardModule.openAccessibilitySettings()} />
        <Boton titulo="3. Excluir de optimización de batería" variante="secundario" onPress={() => GuardModule.requestIgnoreBatteryOptimizations()} />
        {Platform.OS === 'android' && Number(Platform.Version) >= 33 && (
          <Boton
            titulo="4. Permitir notificaciones"
            variante="secundario"
            onPress={() => PermissionsAndroid.request(PermissionsAndroid.PERMISSIONS.POST_NOTIFICATIONS).then(refrescar)}
          />
        )}
        <Boton
          titulo="5. Permitir ubicación precisa"
          variante="secundario"
          onPress={() => PermissionsAndroid.request(PermissionsAndroid.PERMISSIONS.ACCESS_FINE_LOCATION).then(refrescar)}
        />
        {permisos?.ubicacionPrecisa && (
          <Boton
            titulo="6. Ubicación «Permitir todo el tiempo»"
            variante="secundario"
            onPress={() =>
              // Android 11+ no muestra diálogo: lleva a los ajustes de ubicación de la app.
              PermissionsAndroid.request(PermissionsAndroid.PERMISSIONS.ACCESS_BACKGROUND_LOCATION).then(refrescar)
            }
          />
        )}
        <Boton
          titulo="7. Acceso a estadísticas de uso (opcional)"
          variante="secundario"
          onPress={() => GuardModule.openUsageAccessSettings()}
        />
      </Seccion>

      <ProteccionVisual />

      <Seccion titulo={`Latencia de bloqueo (objetivo < ${LATENCY_TARGET_MS} ms)`}>
        {stats ? (
          <Tarjeta>
            <Texto>Muestras: {stats.count}</Texto>
            <Texto tono={stats.p95 < LATENCY_TARGET_MS ? 'bien' : 'mal'}>
              p50 {stats.p50} ms · p95 {stats.p95} ms
            </Texto>
            <Texto tono="suave">
              mín {stats.min} · máx {stats.max} · {stats.underTargetPct} % bajo objetivo
            </Texto>
          </Tarjeta>
        ) : (
          <Texto tono="suave">Clasifica una app como Ocio y ábrela cuando esté bloqueada.</Texto>
        )}
      </Seccion>

      <Seccion titulo="Ciclo de vida del servicio">
        {ciclo.length === 0 && <Texto tono="suave">Sin eventos todavía.</Texto>}
        {ciclo.map(e => (
          <Texto key={`${e.at}-${e.type}`} tono="suave">
            {fechaHora(e.at)} · {e.type}
          </Texto>
        ))}
        <Boton titulo="Refrescar" variante="secundario" onPress={refrescar} />
        <Boton
          titulo="Borrar log"
          variante="secundario"
          onPress={() => {
            GuardModule.clearSpikeLog();
            refrescar();
          }}
        />
      </Seccion>
    </ScrollView>
  );
}
