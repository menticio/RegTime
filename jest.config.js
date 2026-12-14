module.exports = {
  preset: '@react-native/jest-preset',
  // La primera transformación de react-native en frío supera los 5 s por defecto en equipos modestos.
  testTimeout: 30000,
};
