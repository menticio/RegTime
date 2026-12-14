# Contexto Geográfico y Franja Horaria

> Dos dimensiones **ortogonales**. El Gatekeeper combina ambas; ninguna mezcla tiempo y lugar en un solo estado.

## 1. Contexto (lugar)
| Contexto | Cómo se determina |
|---|---|
| `CASA` | Conectado a un SSID de una zona `CASA`, o dentro de su geocerca. |
| `EMPRESA` | Conectado a un SSID de una zona `EMPRESA`, o dentro de su geocerca. |
| `TRANSITO` | Salió de `CASA` o `EMPRESA` durante `MANANA`, `JORNADA` o el regreso de `TARDE_NOCHE`, y no ha entrado a otra zona en las últimas 3 h. |
| `DESCONOCIDO` | Cualquier otro caso (sin señal, SSID ilegible, fin de semana fuera de zonas). Nunca se asume `EMPRESA` ni `CASA`. |

- **Señal primaria:** Wi-Fi (`ConnectivityManager.NetworkCallback`, inmediata y barata).
- **Señal secundaria:** geocercas de Play Services (pueden tardar minutos); se re-registran tras reiniciar el teléfono o cambiar los proveedores de ubicación.
- Cada cambio de contexto se registra en `eventos_auditoria` (`tipo = CONTEXTO`).

## 2. Franja horaria (tiempo, derivada del perfil efectivo)
| Franja | Rango por defecto | Efecto principal |
|---|---|---|
| `MANANA` | hora_despertar → `jornada_inicio` (o 12:00 si el perfil no tiene jornada) | Prioriza la rutina matutina. |
| `JORNADA` | `jornada_inicio` → `jornada_fin` (ej. 08:00–17:00); no existe si el perfil no tiene jornada | Seguimiento de obligaciones `EMPRESA`. |
| `TARDE_NOCHE` | fin de jornada → hora_limite_noche | Cierre de tareas, ventana de ocio condicional, check-in nocturno. |
| `DESCANSO` | hora_limite_noche → hora_despertar | Entretenimiento bloqueado; pertenece al día lógico anterior. |

## 3. Combinaciones relevantes
- `EMPRESA` × cualquier franja → regla `CONTEXTO_LABORAL`.
- `TRANSITO` → retos de inglés en modo práctica (sin concesión) si están habilitados.
- `DESCANSO` × cualquier contexto → regla `HORARIO_DESCANSO`.

## 4. Implementación (Fase 3)
- **`ContextTracker`** guarda las señales en memoria y deriva el contexto al leer (`ContextoDeriver`, función pura). Cada transición se audita con las señales en `payload_json`; tras la muerte del proceso se restauran desde el último evento `CONTEXTO`.
- **Prioridad:** el Wi-Fi manda sobre la geocerca. Un SSID ilegible (`<unknown ssid>`, sin permiso de ubicación), desconocido o presente en zonas de tipos distintos no cuenta como zona; estar dentro de geocercas `CASA` y `EMPRESA` a la vez tampoco (RN-03).
- **`TRANSITO`:** salida de una zona hace ≤ 3 h, en `MANANA`/`JORNADA`/`TARDE_NOCHE` (franja del instante de la salida) y en un **día laboral**, entendido como un día cuyo perfil efectivo tiene jornada. Un fin de semana sin jornada fuera de zonas queda `DESCONOCIDO`.
- **Señales:** `WifiContextSource` (`NetworkCallback`; en Android 12+ con `FLAG_INCLUDE_LOCATION_INFO`). `GeofenceSource` registra geocercas de Play Services con disparo inicial `ENTER | EXIT` para corregir señales restauradas; se re-registran al iniciar el proceso, tras el arranque o una actualización de la app (`BootReceiver`), al guardar zonas y en cada health-check (15 min).
- **Validación de tareas `UBICACION`:** primero el SSID de la zona; si no, una lectura puntual de `LocationManager` (timeout 15 s, sin Play Services). Dentro del radio → `VERIFICADA`. *Mock* → rechazo y evento `MANIPULACION`. Sin lectura o precisión peor que `max(radio, 100 m)` → fallo técnico; solo entonces se acepta la alternativa (RN-06, cupo RN-09).
- **Permisos:** ubicación precisa para leer el SSID y validar tareas; "Permitir todo el tiempo" para recibir el SSID en segundo plano y para las geocercas.

