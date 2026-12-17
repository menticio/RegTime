/**
 * Onboarding de permisos (CU-12), protección visual (CU-09) y diagnóstico del spike de la Fase 0.
 */
import React, {useCallback, useEffect, useMemo, useState} from 'react';
import {AppState, PermissionsAndroid, Platform, StyleSheet, View} from 'react-native';
import {ProteccionVisual} from '../components/ProteccionVisual';
import {Boton, MensajeError, Pantalla, Seccion, Separador, Texto} from '../components/ui';
import GuardModule, {type Permisos, type SpikeLogEntry} from '../native/NativeGuardModule';
import {mensajeDeError} from '../native/errors';
import {computeLatencyStats, LATENCY_TARGET_MS} from '../spike/latencyStats';

const LOG_LIMIT = 200;

function fechaHora(epochMs: number): string {
  return epochMs ? new Date(epochMs).toLocaleString() : '—';
}

type PasoPermiso = {
  texto: string;
  ayuda?: string;
  /** undefined = paso sin estado consultable (solo se abre). */
  ok?: boolean;
  accion?: {titulo: string; onPress: () => void};
};

/** Un permiso con su estado y, si falta, el botón que lo concede al lado. */
function FilaPermiso({paso}: {paso: PasoPermiso}) {
  const tono = paso.ok === undefined ? 'normal' : paso.ok ? 'bien' : 'mal';
  const marca = paso.ok === undefined ? '•' : paso.ok ? '✓' : '✗';
  return (
    <View style={fp.fila}>
      <View style={fp.filaTexto}>
        <Texto tono={tono}>{`${marca} ${paso.texto}`}</Texto>
        {paso.ayuda ? <Texto tono="suave">{paso.ayuda}</Texto> : null}
      </View>
      {paso.accion && !paso.ok ? (
        <View style={fp.filaAccion}>
          <Boton titulo={paso.accion.titulo} variante="secundario" onPress={paso.accion.onPress} />
        </View>
      ) : null}
    </View>
  );
}

const fp = StyleSheet.create({
  fila: {flexDirection: 'row', alignItems: 'center', gap: 12},
  filaTexto: {flex: 1},
  filaAccion: {marginTop: -10},
});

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

  const stats = useMemo(() => computeLatencyStats(log.filter(e => e.type === 'BLOCK').map(e => e.latencyMs)), [log]);
  const ciclo = log.filter(e => e.type !== 'BLOCK').slice(0, 15);

  const pasos: PasoPermiso[] = [
    {
      texto: 'Ajustes restringidos',
      ayuda: 'En Info de la app: ⋮ → Permitir ajustes restringidos (antes de la accesibilidad).',
      accion: {
        titulo: 'Abrir',
        onPress: () => GuardModule.openAppDetailsSettings(),
      },
    },
    {
      texto: 'Servicio de accesibilidad',
      ok: permisos?.accessibilityEnabled ?? false,
      accion: {
        titulo: 'Activar',
        onPress: () => GuardModule.openAccessibilitySettings(),
      },
    },
    {
      texto: 'Servicio conectado',
      ayuda: permisos?.serviceConnected ? `Desde ${fechaHora(permisos.serviceConnectedAt)}` : 'Se conecta al activar la accesibilidad.',
      ok: permisos?.serviceConnected ?? false,
    },
    {
      texto: 'Sin optimización de batería',
      ok: permisos?.ignoringBatteryOptimizations ?? false,
      accion: {
        titulo: 'Excluir',
        onPress: () => GuardModule.requestIgnoreBatteryOptimizations(),
      },
    },
    ...(Platform.OS === 'android' && Number(Platform.Version) >= 33
      ? [
          {
            texto: 'Notificaciones',
            ok: permisos?.notificationsEnabled ?? false,
            accion: {
              titulo: 'Permitir',
              onPress: () => PermissionsAndroid.request(PermissionsAndroid.PERMISSIONS.POST_NOTIFICATIONS).then(refrescar),
            },
          },
        ]
      : []),
    {
      texto: 'Ubicación precisa',
      ayuda: 'Red Wi-Fi y tareas de ubicación.',
      ok: permisos?.ubicacionPrecisa ?? false,
      accion: {
        titulo: 'Permitir',
        onPress: () => PermissionsAndroid.request(PermissionsAndroid.PERMISSIONS.ACCESS_FINE_LOCATION).then(refrescar),
      },
    },
    {
      texto: 'Ubicación todo el tiempo',
      ayuda: permisos?.ubicacionPrecisa ? 'Contexto y geocercas.' : 'Primero permite la ubicación precisa.',
      ok: permisos?.ubicacionSegundoPlano ?? false,
      // Android 11+ no muestra diálogo: lleva a los ajustes de ubicación de la app.
      accion: permisos?.ubicacionPrecisa
        ? {
            titulo: 'Permitir',
            onPress: () => PermissionsAndroid.request(PermissionsAndroid.PERMISSIONS.ACCESS_BACKGROUND_LOCATION).then(refrescar),
          }
        : undefined,
    },
    {
      texto: 'Estadísticas de uso (opcional)',
      ayuda: 'Minutos en apps de ocio en Métricas.',
      ok: permisos?.estadisticasUso ?? false,
      accion: {
        titulo: 'Abrir',
        onPress: () => GuardModule.openUsageAccessSettings(),
      },
    },
  ];
  const concedidos = pasos.filter(x => x.ok).length;

  return (
    <Pantalla
      titulo="Permisos"
      descripcion={`Lo que RegTime necesita para aplicar tus reglas. Motor nativo: ${
        GuardModule.ping() === 'pong' ? 'conectado' : 'sin respuesta'
      }.`}
      alRefrescar={refrescar}
    >
      <MensajeError mensaje={error} />
      <Seccion titulo={`Permisos (${concedidos}/${pasos.filter(x => x.ok !== undefined).length})`}>
        {permisos && (
          <Texto tono="suave">
            {permisos.manufacturer} {permisos.model} · Android API {permisos.sdkInt}
          </Texto>
        )}
        {pasos.map(paso => (
          <React.Fragment key={paso.texto}>
            <Separador />
            <FilaPermiso paso={paso} />
          </React.Fragment>
        ))}
      </Seccion>
      <ProteccionVisual />

      <Seccion titulo={`Latencia de bloqueo (objetivo < ${LATENCY_TARGET_MS} ms)`}>
        {stats ? (
          <>
            <Texto>Muestras: {stats.count}</Texto>
            <Texto tono={stats.p95 < LATENCY_TARGET_MS ? 'bien' : 'mal'}>
              p50 {stats.p50} ms · p95 {stats.p95} ms
            </Texto>
            <Texto tono="suave">
              mín {stats.min} · máx {stats.max} · {stats.underTargetPct} % bajo objetivo
            </Texto>
          </>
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
        <Boton
          titulo="Borrar registro"
          variante="secundario"
          onPress={() => {
            GuardModule.clearSpikeLog();
            refrescar();
          }}
        />
      </Seccion>
    </Pantalla>
  );
}
