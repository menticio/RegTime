import {diasDesdeMascara, mascaraDesdeDias, normalizarHora} from '../src/utils/hora';

describe('normalizarHora', () => {
  it.each([
    ['4:00', '04:00'],
    ['0400', '04:00'],
    ['23:00', '23:00'],
    ['  7:5 ', null],
    ['24:00', null],
    ['12:60', null],
    ['abc', null],
    ['', ''],
  ])('%s → %s', (entrada, esperado) => {
    expect(normalizarHora(entrada)).toBe(esperado);
  });
});

describe('máscara de días', () => {
  it('L-V = 31 y vuelve a la lista', () => {
    const lv = [true, true, true, true, true, false, false];
    expect(mascaraDesdeDias(lv)).toBe(31);
    expect(diasDesdeMascara(31)).toEqual(lv);
  });

  it('fin de semana = 96', () => {
    expect(mascaraDesdeDias(diasDesdeMascara(96))).toBe(96);
    expect(diasDesdeMascara(96)[6]).toBe(true);
  });
});
