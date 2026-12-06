ADR-003: Inferencia Visual 100 % On-Device y Descarte Inmediato de Imágenes
Estado: Aceptado

Contexto: El sistema necesita verificar condiciones físicas (como una cama tendida con luz adecuada) y detectar contenido explícito o morboso en pantalla para aplicar advertencias y el bloqueo de 20 a 40 minutos al tercer strike. Enviar capturas o fotos a un servidor externo aumentaría la latencia, consumiría ancho de banda y generaría cargas innecesarias de almacenamiento.

Decisión: Ejecutar toda la evaluación visual localmente en el dispositivo mediante modelos ligeros on-device y descartar la imagen o fotograma inmediatamente tras obtener el resultado o clasificación, conservando únicamente el estado o evento estructurado.

Alternativas consideradas:

Análisis en servidor remoto (Cloud Vision / APIs externas): Mayor latencia para expulsiones rápidas, dependencia de conectividad y mayor volumen de datos transmitidos.

Guardar todas las imágenes capturadas: Ocuparía espacio innecesario y complicaría la gestión de archivos sin aportar valor analítico continuo.

Consecuencias:

Positivas: Baja latencia de respuesta, ahorro de espacio y datos móviles, y operación sin conexión.

Negativas: El tamaño y precisión del modelo quedan condicionados por la capacidad de cómputo y memoria del teléfono, y requieren manejo explícito de baja luminosidad.