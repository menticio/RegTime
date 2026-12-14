export type LatencyStats = {
  count: number;
  min: number;
  p50: number;
  p95: number;
  max: number;
  /** Porcentaje de muestras por debajo del objetivo de la Fase 0 (500 ms). */
  underTargetPct: number;
};

export const LATENCY_TARGET_MS = 500;

/** Percentil por el método nearest-rank sobre una lista ya ordenada. */
function percentile(sorted: number[], p: number): number {
  const rank = Math.ceil((p / 100) * sorted.length);
  return sorted[Math.min(sorted.length, Math.max(1, rank)) - 1];
}

export function computeLatencyStats(samples: number[]): LatencyStats | null {
  const valid = samples.filter(v => Number.isFinite(v) && v >= 0);
  if (valid.length === 0) {
    return null;
  }
  const sorted = [...valid].sort((a, b) => a - b);
  const under = sorted.filter(v => v < LATENCY_TARGET_MS).length;
  return {
    count: sorted.length,
    min: sorted[0],
    p50: percentile(sorted, 50),
    p95: percentile(sorted, 95),
    max: sorted[sorted.length - 1],
    underTargetPct: Math.round((under / sorted.length) * 100),
  };
}
