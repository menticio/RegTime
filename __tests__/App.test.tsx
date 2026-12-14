/**
 * @format
 */

import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import App from '../App';

jest.mock('../src/native/NativeGuardModule', () => ({
  __esModule: true,
  default: {
    ping: () => 'pong',
    getEstadoDia: jest.fn(() =>
      Promise.resolve({
        fechaLogica: '2026-12-14',
        fase: 'RUTINA_PENDIENTE',
        franja: 'MANANA',
        motivosSinOcio: ['RUTINA_PENDIENTE'],
        modoEstricto: false,
        perfilId: 'p1',
        perfilNombre: 'General',
        pasosCompletados: 0,
        pasosTotales: 1,
        tareasVerificadas: 0,
        tareasTotales: 0,
        checkinEstaNocheHecho: false,
        fechaCheckinObjetivo: '2026-12-14',
        concesionHastaMs: -1,
      }),
    ),
    getTareasHoy: jest.fn(() => Promise.resolve([])),
    getFocus: jest.fn(() => Promise.resolve({sesionId: ''})),
  },
}));

test('renders correctly', async () => {
  await ReactTestRenderer.act(async () => {
    ReactTestRenderer.create(<App />);
  });
});
