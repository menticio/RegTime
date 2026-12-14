/**
 * Fase 0 — pantalla de diagnóstico del spike de bloqueo.
 * Mide: latencia evento → pantalla de bloqueo, supervivencia del servicio y permisos.
 * Se reemplaza por las pantallas reales en la Fase 1.
 */
import React, {useCallback, useEffect, useMemo, useState} from 'react';
import {
  AppState,
  Pressable,
  ScrollView,
  StyleSheet,
  Switch,
  Text,
  TextInput,
  View,
} from 'react-native';
import GuardModule, {
  type LaunchableApp,
  type SpikeLogEntry,
  type SpikeStatus,
} from '../native/NativeGuardModule';
import {computeLatencyStats, LATENCY_TARGET_MS} from '../spike/latencyStats';

const LOG_LIMIT = 200;

function formatTime(epochMs: number): string {
  if (!epochMs) {
    return '—';
  }
  const d = new Date(epochMs);
  return `${d.toLocaleDateString()} ${d.toLocaleTimeString()}`;
}

function Row({label, value, ok}: {label: string; value: string; ok?: boolean}) {
  return (
    <View style={styles.row}>
      <Text style={styles.rowLabel}>{label}</Text>
      <Text style={[styles.rowValue, ok === false && styles.bad, ok && styles.good]}>
        {value}
      </Text>
    </View>
  );
}

function ActionButton({title, onPress}: {title: string; onPress: () => void}) {
  return (
    <Pressable style={styles.button} onPress={onPress}>
      <Text style={styles.buttonText}>{title}</Text>
    </Pressable>
  );
}

export default function SpikeScreen() {
  const [status, setStatus] = useState<SpikeStatus | null>(null);
  const [apps, setApps] = useState<LaunchableApp[]>([]);
  const [log, setLog] = useState<SpikeLogEntry[]>([]);
  const [filter, setFilter] = useState('');
  const [error, setError] = useState<string | null>(null);

  const refresh = useCallback(async () => {
    try {
      const [s, l] = await Promise.all([
        GuardModule.getSpikeStatus(),
        GuardModule.getSpikeLog(LOG_LIMIT),
      ]);
      setStatus(s);
      setLog(l);
      setError(null);
    } catch (e) {
      setError(String(e));
    }
  }, []);

  // Kotlin es la fuente de verdad: se consulta al montar y al volver a primer plano.
  useEffect(() => {
    refresh();
    GuardModule.getLaunchableApps().then(setApps, e => setError(String(e)));
    const sub = AppState.addEventListener('change', state => {
      if (state === 'active') {
        refresh();
      }
    });
    return () => sub.remove();
  }, [refresh]);

  const blocked = useMemo(() => new Set(status?.blockedPackages ?? []), [status]);

  const toggle = (pkg: string, value: boolean) => {
    const next = new Set(blocked);
    if (value) {
      next.add(pkg);
    } else {
      next.delete(pkg);
    }
    GuardModule.setBlockedPackages([...next]);
    refresh();
  };

  const stats = useMemo(
    () =>
      computeLatencyStats(log.filter(e => e.type === 'BLOCK').map(e => e.latencyMs)),
    [log],
  );
  const lifecycle = log.filter(e => e.type !== 'BLOCK');

  const visibleApps = apps.filter(
    a =>
      blocked.has(a.packageName) ||
      a.label.toLowerCase().includes(filter.toLowerCase()) ||
      a.packageName.includes(filter.toLowerCase()),
  );

  return (
    <ScrollView style={styles.screen} contentContainerStyle={styles.content}>
      <Text style={styles.title}>RegTime · Fase 0</Text>
      <Text style={styles.subtitle}>Puente: {GuardModule.ping()}</Text>
      {error && <Text style={styles.bad}>{error}</Text>}

      <Text style={styles.section}>Dispositivo y permisos</Text>
      {status && (
        <>
          <Row
            label="Teléfono"
            value={`${status.manufacturer} ${status.model} · API ${status.sdkInt}`}
          />
          <Row
            label="Accesibilidad habilitada"
            value={status.accessibilityEnabled ? 'Sí' : 'No'}
            ok={status.accessibilityEnabled}
          />
          <Row
            label="Servicio conectado"
            value={status.serviceConnected ? 'Sí' : 'No'}
            ok={status.serviceConnected}
          />
          <Row label="Última conexión" value={formatTime(status.serviceConnectedAt)} />
          <Row
            label="Sin optimización de batería"
            value={status.ignoringBatteryOptimizations ? 'Sí' : 'No'}
            ok={status.ignoringBatteryOptimizations}
          />
        </>
      )}
      <ActionButton
        title="1. Info de la app (⋮ → Permitir ajustes restringidos)"
        onPress={() => GuardModule.openAppDetailsSettings()}
      />
      <ActionButton
        title="2. Activar servicio de accesibilidad"
        onPress={() => GuardModule.openAccessibilitySettings()}
      />
      <ActionButton
        title="3. Excluir de optimización de batería"
        onPress={() => GuardModule.requestIgnoreBatteryOptimizations()}
      />

      <Text style={styles.section}>Latencia de bloqueo (objetivo {'<'} {LATENCY_TARGET_MS} ms)</Text>
      {stats ? (
        <>
          <Row label="Muestras" value={String(stats.count)} />
          <Row
            label="p50 / p95"
            value={`${stats.p50} / ${stats.p95} ms`}
            ok={stats.p95 < LATENCY_TARGET_MS}
          />
          <Row label="mín / máx" value={`${stats.min} / ${stats.max} ms`} />
          <Row
            label={`Bajo ${LATENCY_TARGET_MS} ms`}
            value={`${stats.underTargetPct} %`}
            ok={stats.underTargetPct >= 95}
          />
        </>
      ) : (
        <Text style={styles.muted}>Bloquea una app de prueba y ábrela varias veces.</Text>
      )}

      <Text style={styles.section}>Ciclo de vida del servicio</Text>
      {lifecycle.length === 0 ? (
        <Text style={styles.muted}>Sin eventos todavía.</Text>
      ) : (
        lifecycle.slice(0, 20).map(e => (
          <Row key={`${e.at}-${e.type}`} label={formatTime(e.at)} value={e.type} />
        ))
      )}
      <ActionButton title="Refrescar" onPress={refresh} />
      <ActionButton
        title="Borrar log"
        onPress={() => {
          GuardModule.clearSpikeLog();
          refresh();
        }}
      />

      <Text style={styles.section}>Apps a bloquear</Text>
      <TextInput
        style={styles.input}
        placeholder="Filtrar apps…"
        placeholderTextColor="#777"
        value={filter}
        onChangeText={setFilter}
      />
      {visibleApps.map(app => (
        <View key={app.packageName} style={styles.row}>
          <View style={styles.appInfo}>
            <Text style={styles.rowValue}>{app.label}</Text>
            <Text style={styles.muted}>{app.packageName}</Text>
          </View>
          <Switch
            value={blocked.has(app.packageName)}
            onValueChange={v => toggle(app.packageName, v)}
          />
        </View>
      ))}
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  screen: {flex: 1, backgroundColor: '#121218'},
  content: {padding: 20, paddingTop: 48, paddingBottom: 48},
  title: {color: '#fff', fontSize: 24, fontWeight: '700'},
  subtitle: {color: '#aaa', marginBottom: 8},
  section: {color: '#fff', fontSize: 17, fontWeight: '600', marginTop: 24, marginBottom: 8},
  row: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
    paddingVertical: 6,
    borderBottomWidth: StyleSheet.hairlineWidth,
    borderBottomColor: '#333',
  },
  rowLabel: {color: '#aaa', flexShrink: 1, marginRight: 12},
  rowValue: {color: '#eee'},
  appInfo: {flexShrink: 1, marginRight: 12},
  good: {color: '#5ad17a'},
  bad: {color: '#ff6b6b'},
  muted: {color: '#777', fontSize: 12},
  button: {backgroundColor: '#2a2a38', padding: 12, borderRadius: 8, marginTop: 8},
  buttonText: {color: '#fff'},
  input: {
    backgroundColor: '#1d1d26',
    color: '#fff',
    padding: 10,
    borderRadius: 8,
    marginBottom: 8,
  },
});
