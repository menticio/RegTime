jest.mock('../src/native/NativeGuardModule', () => ({__esModule: true, default: {}}));

import {aZonaNativa} from '../src/screens/ZonasScreen';

const base = {id: '', nombre: 'Casa', tipo: 'CASA' as const, latitud: '', longitud: '', radio: '150', ssids: ['Casa5G'], nuevaRed: ''};

test('zona solo con Wi-Fi no lleva coordenadas', () => {
  const z = aZonaNativa(base);
  expect(typeof z).toBe('object');
  expect(z).toMatchObject({tieneCoordenadas: false, radioMetros: 150, ssids: ['Casa5G']});
});

test('acepta coma decimal y exige latitud y longitud juntas', () => {
  expect(aZonaNativa({...base, latitud: '4,6097', longitud: '-74.0817'})).toMatchObject({tieneCoordenadas: true, latitud: 4.6097});
  expect(typeof aZonaNativa({...base, latitud: '4.6'})).toBe('string');
  expect(typeof aZonaNativa({...base, latitud: 'abc', longitud: '1'})).toBe('string');
});
