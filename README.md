# RegTime

App personal Android de gestión consciente del tiempo, hábitos y bienestar digital.
React Native (UI) + Kotlin nativo (motor de reglas, servicios, persistencia).

- Documentación y decisiones: [`Documentation/`](Documentation/) — empieza por `04-srs.md` y `06-estructura-y-contrato-rn-kotlin.md`.
- Solo Android 11+ (minSdk 30). Distribución por sideload.

## Requisitos
- Node 22 (via nvm), JDK 17, Android SDK (platform 37, NDK, CMake).
- `ANDROID_HOME` y `JAVA_HOME` definidos.
- Teléfono con depuración USB (`adb devices`).

## Ejecutar
```bash
npm install
npm start            # Metro
npm run android      # compila e instala en el teléfono
```
