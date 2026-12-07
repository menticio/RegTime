ADR-001: Arquitectura Híbrida React Native + Kotlin Nativo
Estado: Aceptado

Contexto: La aplicación requiere interfaces ágiles para planificación nocturna, rutina matutina, retos de inglés y visualización de métricas, pero al mismo tiempo exige servicios persistentes en segundo plano, monitoreo de aplicación activa, Geofencing/Wi-Fi, temporizadores ligados a reglas y escaneo visual local. En Android, el ciclo de vida de JavaScript por sí solo es frágil para tareas continuas de sistema y permisos profundos.

Decisión: Construir la capa de interfaz y experiencia de usuario en React Native (TypeScript) y delegar el motor de reglas, servicios en segundo plano, adaptadores del sistema operativo y ejecución de modelos locales a Kotlin Nativo, comunicados mediante módulos nativos y eventos.

Alternativas consideradas:

100% React Native / Expo puro: Más rápido en UI inicial, pero limitado o frágil para servicios nativos continuos, intercepción rápida y control fino del ciclo de vida en segundo plano.

100% Kotlin Nativo (Jetpack Compose): Excelente integración con Android, pero mayor costo de tiempo para iterar pantallas y analítica visual frente a lo que ya dominas en React Native.

Consecuencias:

Positivas: Aprovecha experiencia previa, desacopla la UI del motor de control y garantiza estabilidad en segundo plano.

Negativas: Requiere mantener el contrato y puente de comunicación entre Kotlin y TypeScript, además de probar en dispositivo físico Android.