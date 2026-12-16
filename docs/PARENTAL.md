# Control parental

El control parental se gestiona **desde el móvil**, con un panel web que sirve la propia tele en el
wifi de casa. En la tele no hay PIN que se pueda ver o adivinar: lo bloqueado solo se desbloquea
desde un móvil vinculado.

## Cómo funciona

1. En la tele: *Opciones del launcher → Control parental → Activar*. La tele muestra un QR.
2. El móvil (en el mismo wifi) escanea el QR y queda **vinculado** (una cookie de larga duración).
3. Mientras haya un móvil vinculado, la tele **no** deja vincular otro: los siguientes móviles se
   añaden desde el panel (*Dispositivos → Vincular otro móvil*), que muestra su propio QR.
4. El servicio de accesibilidad «TV Launcher · Botón Home y control parental» vigila qué app está
   delante (también si se abre desde el inicio original, la búsqueda por voz o una recomendación) y,
   si no se puede usar, la tapa con la pantalla de bloqueo y vuelve al inicio.

**TCL:** sus teles traen «Safety Guard», que bloquea el inicio automático de las apps instaladas
(`APP_AUTO_START` en `ignore`). Si tras reiniciar la tele el control no se aplica a las apps
abiertas fuera del launcher, da el permiso en Safety Guard → Permission Shield → Auto Launch
Permission, o por ADB:
`adb shell "appops set com.mappscreen.tvlauncher APP_AUTO_START allow; appops write-settings"`.
(Pendiente de comprobar en una TCL real.)

Si se pierden todos los móviles vinculados: `adb shell pm clear com.mappscreen.tvlauncher` (borra
todos los datos del launcher, también favoritos y templates instalados).

## Reglas

- **Modo de cada app:** `allowed` (permitida), `limit` (límite diario en minutos) o `blocked`.
- **Apps nuevas:** con `blockNewApps`, una app instalada después de activar el control queda
  bloqueada hasta que se le dé un modo desde el panel (`isNew: true`).
- **Horario por día:** `all` (sin límite), `window` (de `from` a `to`; si `to` ≤ `from` termina al
  día siguiente, p. ej. 17:00–01:00) o `none` (nada ese día). Fuera de horario se bloquean todas
  las apps; el inicio del launcher sigue funcionando.
- **Proteger Ajustes:** `protectSettings` bloquea los Ajustes del sistema, la tienda de apps
  (Play Store, Amazon Appstore) y la pantalla de desinstalar del sistema, para que no se pueda
  quitar el servicio de accesibilidad ni desinstalar el launcher (por ejemplo, con una pulsación
  larga en el inicio de Google TV). Estas apps no salen en la lista `apps` del panel: se abren
  todas a la vez con `{"action":"unlock","package":"settings"}`.
- **Bloquear todo ahora** (`lockedNow`): bloquea todas las apps (también las desbloqueadas una a
  una) hasta que se quite desde el panel.
- **Pausa** (`pausedUntil`): el control no se aplica hasta esa hora (modo adultos).
- **Desbloqueo de una app** (`unlockedUntil`): la app se puede usar hasta esa hora, aunque esté
  bloqueada, fuera de horario o sin tiempo.
- **Tiempo extra** (`bonusMinutes`): minutos que se suman hoy al límite diario de una app.
- El uso se cuenta por app y por día (hora local), solo con la pantalla encendida.

Orden de evaluación: control desactivado o en pausa → permitida · app exenta (el propio launcher,
el inicio original, apps no lanzables) → permitida · `lockedNow` → `locked_now` (también para
las apps desbloqueadas) · desbloqueo de la app vigente → permitida · Ajustes protegidos →
`settings` · app bloqueada → `blocked` · app nueva → `new_app` · fuera de horario → `schedule` ·
sin tiempo → `time_up` · si no, permitida.

## API del panel

Servidor HTTP en la tele: `http://<ip-de-la-tele>:8642/` (si el puerto está ocupado, 8643…8650).
Solo acepta conexiones desde direcciones de red local.

### Autenticación

- `POST /api/pair` con `{"code":"ABCDEFGH","name":"iPhone"}` vincula el móvil y responde
  `{"ok":true}` con la cookie `tvl` (HttpOnly, SameSite=Strict, 10 años). Errores: `403
  {"error":"bad_code"}`, `429 {"error":"too_many_attempts"}`.
- El código de vinculación tiene 8 caracteres de `23456789ABCDEFGHJKMNPQRSTUVWXYZ`, caduca a los
  10 minutos y se anula tras 5 intentos fallidos. La URL del QR es
  `http://<ip>:<puerto>/#pair=ABCDEFGH` (el código va en el fragmento, nunca llega al servidor
  salvo en el POST).
- Todas las demás rutas `/api/*` necesitan la cookie; si no, `401 {"error":"unauthorized"}`.
- Todos los `POST` deben llevar `Content-Type: application/json` y la cabecera `X-TVL: 1`
  (protección CSRF); si no, `403 {"error":"csrf"}`.
- Los cuerpos y respuestas son JSON UTF-8. Errores de validación: `400 {"error":"…"}`.

### `GET /api/state`

```json
{
  "tv": { "name": "Chromecast", "now": 1765900000000, "day": 2, "minute": 1050, "time": "17:30" },
  "guard": { "accessibility": true },
  "watching": { "package": "com.google.android.youtube.tv", "label": "YouTube", "since": 1765899000000 },
  "status": { "allowedNow": true, "reason": null, "until": "21:00", "next": null },
  "settings": {
    "enabled": true,
    "protectSettings": true,
    "blockNewApps": true,
    "lockedNow": false,
    "pausedUntil": 0,
    "schedule": [
      { "day": 1, "mode": "window", "from": "17:00", "to": "21:00" },
      { "day": 2, "mode": "window", "from": "17:00", "to": "21:00" },
      { "day": 3, "mode": "window", "from": "17:00", "to": "21:00" },
      { "day": 4, "mode": "window", "from": "17:00", "to": "21:00" },
      { "day": 5, "mode": "window", "from": "17:00", "to": "23:00" },
      { "day": 6, "mode": "all" },
      { "day": 7, "mode": "all" }
    ]
  },
  "apps": [
    {
      "package": "com.google.android.youtube.tv", "label": "YouTube", "category": "video",
      "mode": "limit", "limitMinutes": 30, "usedMinutes": 12, "bonusMinutes": 0,
      "unlockedUntil": 0, "isNew": false, "blockedNow": false, "reason": null
    }
  ],
  "devices": [
    { "id": "k3j…", "name": "iPhone", "pairedAt": 1765800000000, "lastSeen": 1765900000000, "current": true }
  ]
}
```

- `day`: 1 = lunes … 7 = domingo (hora local de la tele). `minute`: minuto del día (0–1439).
- `watching` es `null` si no hay ninguna app delante (inicio del launcher, pantalla apagada…).
- `status` es el estado general de la tele (sin contar el modo de cada app): `allowedNow`,
  `reason` (`null`, `locked_now`, `schedule`), `until` (hasta qué hora `HH:MM` se puede ver hoy,
  `null` si no hay fin) y `next` (cuándo vuelve a poderse si ahora no: `{"day":3,"time":"17:00"}`,
  `null` si no se sabe).
- `apps` va ordenada por nombre. `reason` de cada app: `null`, `locked_now`, `settings`,
  `blocked`, `new_app`, `schedule`, `time_up`.
- Las horas (`pausedUntil`, `unlockedUntil`, `now`…) son milisegundos desde 1970 (0 = nada).

### `GET /api/icon?package=<paquete>`

PNG del icono de la app (96 × 96). Cacheable (`Cache-Control: max-age=86400`).

### `GET /api/qr.svg?text=<texto>`

SVG con el QR de `text` (para mostrar el QR de vinculación de otro móvil).

### `POST /api/settings`

Cambia uno o varios campos de `settings` (los que no se envían no cambian):
`{"enabled":true}`, `{"protectSettings":false}`, `{"blockNewApps":true}`,
`{"schedule":[…7 días…]}`. Responde el estado completo (como `GET /api/state`).

### `POST /api/app`

`{"package":"…","mode":"limit","limitMinutes":30}` · `{"package":"…","mode":"blocked"}` ·
`{"package":"…","mode":"allowed"}`. `limitMinutes` entre 5 y 600. Responde el estado completo.

### `POST /api/action`

| Cuerpo | Efecto |
|---|---|
| `{"action":"bonus","package":"…","minutes":15}` | Suma minutos al límite de hoy de esa app |
| `{"action":"unlock","package":"…","minutes":60}` | Desbloquea esa app durante N minutos (`minutes: 0` lo quita) |
| `{"action":"unlock","package":"settings","minutes":15}` | Deja abrir los Ajustes de la tele durante N minutos |
| `{"action":"pause","minutes":60}` | Pausa todo el control N minutos (`0` lo reanuda) |
| `{"action":"lockNow"}` / `{"action":"unlockNow"}` | Bloquea / desbloquea todas las apps ya |

Responde el estado completo.

### Dispositivos

- `POST /api/pair/new` → `{"code":"ABCDEFGH","url":"http://192.168.1.50:8642/#pair=ABCDEFGH","expiresAt":1765900600000}`
  para vincular otro móvil.
- `POST /api/devices/remove` con `{"id":"…"}` desvincula un móvil y responde el estado completo.
  Si es el propio móvil, responde `401 {"error":"unauthorized"}` y borra la cookie.

`settings` incluye también `settingsUnlockedUntil` (hasta cuándo se pueden abrir los Ajustes de
la tele; 0 = protegidos).
