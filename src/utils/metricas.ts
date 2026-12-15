/** Porcentaje entero de `parte` sobre `total`; '—' si no hay total. */
export function porcentaje(parte: number, total: number): string {
  if (total <= 0) {
    return '—';
  }
  return `${Math.round((parte / total) * 100)} %`;
}

/** 0 → '0 min', 65 → '1 h 05 min'; negativo (sin dato) → '—'. */
export function formatoMinutos(minutos: number): string {
  if (minutos < 0) {
    return '—';
  }
  const h = Math.floor(minutos / 60);
  const m = Math.round(minutos % 60);
  return h > 0 ? `${h} h ${String(m).padStart(2, '0')} min` : `${m} min`;
}
