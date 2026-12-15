/** Extrae un mensaje legible de un rechazo del módulo nativo (code + message). */
export function mensajeDeError(e: unknown): string {
  if (e && typeof e === 'object' && 'message' in e) {
    const msg = String((e as {message: unknown}).message);
    return msg || 'Error desconocido';
  }
  return String(e);
}

/** Código del rechazo nativo (E_REGLA, E_CANCELADO…); '' si no lo trae. */
export function codigoDeError(e: unknown): string {
  if (e && typeof e === 'object' && 'code' in e) {
    return String((e as {code: unknown}).code ?? '');
  }
  return '';
}
