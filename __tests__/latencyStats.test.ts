import {computeLatencyStats} from '../src/spike/latencyStats';

describe('computeLatencyStats', () => {
  it('devuelve null sin muestras válidas', () => {
    expect(computeLatencyStats([])).toBeNull();
    expect(computeLatencyStats([-1, NaN])).toBeNull();
  });

  it('calcula percentiles por nearest-rank e ignora valores inválidos', () => {
    const samples = [-1, 100, 200, 300, 400, 500, 600, 700, 800, 900, 1000];
    expect(computeLatencyStats(samples)).toEqual({
      count: 10,
      min: 100,
      p50: 500,
      p95: 1000,
      max: 1000,
      underTargetPct: 40,
    });
  });

  it('con una sola muestra todos los percentiles son esa muestra', () => {
    const stats = computeLatencyStats([250]);
    expect(stats).toMatchObject({p50: 250, p95: 250, underTargetPct: 100});
  });
});
