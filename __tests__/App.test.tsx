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
    getSpikeStatus: jest.fn(() =>
      Promise.resolve({
        accessibilityEnabled: false,
        serviceConnected: false,
        serviceConnectedAt: 0,
        ignoringBatteryOptimizations: false,
        blockedPackages: [],
        sdkInt: 34,
        manufacturer: 'test',
        model: 'jest',
      }),
    ),
    getLaunchableApps: jest.fn(() => Promise.resolve([])),
    getSpikeLog: jest.fn(() => Promise.resolve([])),
    setBlockedPackages: jest.fn(),
    clearSpikeLog: jest.fn(),
    openAccessibilitySettings: jest.fn(),
    openAppDetailsSettings: jest.fn(),
    requestIgnoreBatteryOptimizations: jest.fn(),
  },
}));

test('renders correctly', async () => {
  await ReactTestRenderer.act(async () => {
    ReactTestRenderer.create(<App />);
  });
});
