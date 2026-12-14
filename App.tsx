import React from 'react';
import {StatusBar} from 'react-native';
import SpikeScreen from './src/screens/SpikeScreen';

export default function App() {
  return (
    <>
      <StatusBar barStyle="light-content" />
      <SpikeScreen />
    </>
  );
}
