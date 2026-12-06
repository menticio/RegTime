[MONITOREO_ACTIVO]
        │  (Detecta contenido explícito/morboso en fotograma local)
        ▼
[EXPULSAR_Y_INCREMENTAR_STRIKE]
        │
        ├── strike == 1 ──► [ADVERTENCIA_STRIKE_1] ──► [MONITOREO_ACTIVO]
        ├── strike == 2 ──► [ADVERTENCIA_STRIKE_2] ──► [MONITOREO_ACTIVO]
        └── strike == 3 ──► [BLOQUEO_ENFRIAMIENTO_20_40_MIN]
                                    │
                                    ├── (Cumple ventana de 20–40 min) ──► [MONITOREO_ACTIVO] (reinicia ciclo)
                                    └── (Reincide tras enfriamiento) ───► [BLOQUEO_EXTENDIDO_BLOQUE]


Descarte inmediato: En cada detección, el fotograma analizado se descarta tras obtener el resultado; solo se persiste el evento (ocurrido_en, package_name, numero_strike, bloqueado_hasta).