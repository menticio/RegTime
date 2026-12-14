/** Extrae un mensaje legible de un rechazo del módulo nativo (code + message). */
export function mensajeDeError(e: unknown): string {
  if (e && typeof e === 'object' && 'message' in e) {
    const msg = String((e as {message: unknown}).message);
    return msg || 'Error desconocido';
  }
  return String(e);
}
