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
