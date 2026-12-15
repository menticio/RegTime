/**
 * Enlaces profundos que abre la capa nativa. BlockActivity usa regtime://reto?app=<package>
 * cuando el Gatekeeper pide un reto de inglés (regla 12).
 */
export type Enlace = {tab: 'reto'; paquete: string};

export function parsearEnlace(url: string | null | undefined): Enlace | null {
  if (!url) {
    return null;
  }
  const m = /^regtime:\/\/reto\/?(?:\?(.*))?$/i.exec(url.trim());
  if (!m) {
    return null;
  }
  let paquete = '';
  for (const par of (m[1] ?? '').split('&')) {
    const [clave, valor = ''] = par.split('=');
    if (clave === 'app') {
      try {
        paquete = decodeURIComponent(valor);
      } catch {
        paquete = '';
      }
    }
  }
  // Un package name válido: segmentos alfanuméricos separados por puntos.
  if (!/^[A-Za-z][\w]*(\.[A-Za-z][\w]*)+$/.test(paquete)) {
    paquete = '';
  }
  return {tab: 'reto', paquete};
}
