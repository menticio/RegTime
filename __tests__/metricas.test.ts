import {formatoMinutos, porcentaje} from '../src/utils/metricas';

describe('porcentaje', () => {
  it('redondea y evita dividir por cero', () => {
    expect(porcentaje(2, 3)).toBe('67 %');
    expect(porcentaje(0, 5)).toBe('0 %');
    expect(porcentaje(1, 0)).toBe('—');
  });
});

describe('formatoMinutos', () => {
  it('muestra horas solo desde 60 minutos', () => {
    expect(formatoMinutos(0)).toBe('0 min');
    expect(formatoMinutos(59)).toBe('59 min');
    expect(formatoMinutos(65)).toBe('1 h 05 min');
    expect(formatoMinutos(600)).toBe('10 h 00 min');
  });

  it('sin dato devuelve una raya', () => {
    expect(formatoMinutos(-1)).toBe('—');
  });
});
