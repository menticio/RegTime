/** Normaliza una hora escrita por el usuario a 'HH:MM'. Devuelve null si no es válida; '' si está vacía. */
export function normalizarHora(texto: string): string | null {
  const t = texto.trim();
  if (t === '') {
    return '';
  }
  const m = /^(\d{1,2}):?(\d{2})$/.exec(t);
  if (!m) {
    return null;
  }
  const h = Number(m[1]);
  const min = Number(m[2]);
  if (h > 23 || min > 59) {
    return null;
  }
  return `${String(h).padStart(2, '0')}:${String(min).padStart(2, '0')}`;
}

const DIAS = ['L', 'M', 'X', 'J', 'V', 'S', 'D'];

/* eslint-disable no-bitwise -- máscara de bits documentada en el modelo de datos */
/** Bitmask L=1 … D=64 (Documentation/05-modelo-de-datos.md). */
export function diasDesdeMascara(mask: number): boolean[] {
  return DIAS.map((_, i) => (mask & (1 << i)) !== 0);
}

export function mascaraDesdeDias(dias: boolean[]): number {
  return dias.reduce((acc, on, i) => (on ? acc | (1 << i) : acc), 0);
}

/* eslint-enable no-bitwise */

export const LETRAS_DIAS = DIAS;

export function formatoHora(epochMs: number): string {
  const d = new Date(epochMs);
  return `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`;
}
