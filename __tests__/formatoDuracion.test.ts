jest.mock('../src/native/NativeGuardModule', () => ({__esModule: true, default: {}}));

import {formatoDuracion} from '../src/screens/FocusTimerScreen';

test('formatea segundos como m:ss o h:mm:ss', () => {
  expect(formatoDuracion(0)).toBe('0:00');
  expect(formatoDuracion(65)).toBe('1:05');
  expect(formatoDuracion(25 * 60)).toBe('25:00');
  expect(formatoDuracion(3600 + 2 * 60 + 3)).toBe('1:02:03');
  expect(formatoDuracion(-5)).toBe('0:00');
});
