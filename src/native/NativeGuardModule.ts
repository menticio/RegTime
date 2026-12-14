/**
 * Contrato RN ↔ Kotlin (TurboModule + Codegen).
 * Ver Documentation/06-estructura-y-contrato-rn-kotlin.md.
 *
 * Fase 0: solo los métodos necesarios para el spike de bloqueo.
 */
import type {TurboModule} from 'react-native';
import {TurboModuleRegistry} from 'react-native';

export type SpikeStatus = {
  /** El usuario habilitó el servicio en Ajustes → Accesibilidad. */
  accessibilityEnabled: boolean;
  /** El sistema tiene el servicio conectado ahora mismo. */
  serviceConnected: boolean;
  /** Epoch ms de la última conexión del servicio (0 si nunca). */
  serviceConnectedAt: number;
  ignoringBatteryOptimizations: boolean;
  blockedPackages: string[];
  sdkInt: number;
  manufacturer: string;
  model: string;
};

export type LaunchableApp = {
  packageName: string;
  label: string;
};

export type SpikeLogEntry = {
  /** Epoch ms. */
  at: number;
  /** BLOCK | SERVICE_CONNECTED | SERVICE_UNBOUND | SERVICE_DESTROYED | SERVICE_INTERRUPTED */
  type: string;
  packageName: string;
  /** Latencia evento → primer frame de BlockActivity, en ms (-1 si no aplica). */
  latencyMs: number;
};

export interface Spec extends TurboModule {
  ping(): string;
  getSpikeStatus(): Promise<SpikeStatus>;
  getLaunchableApps(): Promise<LaunchableApp[]>;
  setBlockedPackages(packages: string[]): void;
  getSpikeLog(limit: number): Promise<SpikeLogEntry[]>;
  clearSpikeLog(): void;
  openAccessibilitySettings(): void;
  openAppDetailsSettings(): void;
  requestIgnoreBatteryOptimizations(): void;
}

export default TurboModuleRegistry.getEnforcing<Spec>('GuardModule');
