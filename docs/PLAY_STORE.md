# Google Play

TV Launcher se publica en dos sitios:

| | GitHub (Releases) | Google Play |
|---|---|---|
| Variante de compilación | `github` | `play` |
| Se instala | Por ADB (o descargando el APK) | Desde la Play Store de la tele |
| Actualizaciones | Se actualiza sola desde GitHub ([UPDATES.md](UPDATES.md)) | Las instala Google Play |
| Permisos de instalar paquetes | Sí | No (Google no deja que una app se actualice sola) |
| Dispositivos | Cualquiera (también Fire TV) | Solo teles (Android TV / Google TV) |

Las dos usan el mismo paquete (`com.mappscreen.tvlauncher`) y la misma numeración de versiones.
Como Google firma la versión de Play con su propia clave, **una tele que tiene la versión de
GitHub no puede pasar a la de Play sin desinstalarla antes** (y al revés).

¿Por qué Google Play? Desde el navegador o un pendrive, Play Protect bloquea sin opción las apps
que traen un servicio de accesibilidad (protección contra fraude). Desde Google Play o por ADB no.

## Compilar

`tools\release.ps1` compila las dos a la vez y deja en `dist\`:

- `TVLauncher-X.Y.Z.apk`: la de GitHub (se adjunta al release).
- `TVLauncher-X.Y.Z-play.aab`: la de Play. Se sube a mano en Play Console → *Prueba y publica →
  Producción → Crear versión*.

A mano: `gradlew :app:bundlePlayRelease` → `app\build\outputs\bundle\playRelease\app-play-release.aab`.

**Firma:** el AAB va firmado con la clave de `keystore.properties`, que en Play actúa como *clave
de subida*. Google genera y guarda la clave con la que firma lo que instala (Play App Signing).

## Ficha de Play Store

Gráficos (en `docs/play/`, se regeneran con `tools\play-graphics\render.ps1`):

- Icono 512×512: `icon-512.png`
- Gráfico destacado 1024×500: `feature-es-1024x500.png` (y `feature-en-1024x500.png`)
- Banner de Android TV 1280×720: `tv-banner-1280x720.png`
- Capturas de TV (1920×1080, máximo 8): `docs/play/screenshots/1-…8-….jpg`. Se hicieron en el
  emulador `tvlauncher-tv` en español, con las apps de demostración de `tools/demo-apps` (nombres
  y carátulas inventados: nada de marcas ni pósters reales) y sin las apps de teléfono del
  emulador (`pm disable-user`).

Categoría: **Personalización**. Correo de contacto: el de la cuenta de desarrollador. Política de
privacidad: <https://github.com/engancha2/GoogleTV-Launcher/blob/main/docs/PRIVACY.md>

### Español (es-ES)

**Nombre** (máx. 30): `TV Launcher`

**Descripción breve** (máx. 80):

> Inicio para la tele sin anuncios ni métricas, con control parental en el móvil

**Descripción completa** (máx. 4000):

```
TV Launcher es una pantalla de inicio limpia y rápida para Google TV y Android TV. Sin publicidad, sin métricas y con un control parental que se maneja desde el móvil.

TU TELE, A TU MANERA
• Todas tus apps en una cuadrícula clara, sin anuncios ni recomendaciones que no has pedido.
• Diez estilos para elegir (Noche, Aurora, Cine, Pixel, Zen…), cada uno con su fondo, sus colores y sus tarjetas.
• Widgets: el tiempo, relojes del mundo, noticias, notas, cuenta atrás y estado de la red y del sistema.
• Oculta las apps que no usas y ordena las demás como quieras.
• Filas de contenido: «Continuar viendo» y novedades de las apps compatibles, directamente en el inicio.
• Un asistente de bienvenida te deja la tele lista en un par de minutos.

CONTROL PARENTAL SIN PIN
Los niños acaban adivinando cualquier PIN. Por eso el control parental de TV Launcher se maneja solo desde tu móvil:
• Escanea el código QR de la tele y tendrás un panel en tu red de casa, sin instalar nada.
• Decide qué apps se pueden abrir, pon horarios y límites de tiempo.
• Bloquea la tele al momento o desbloquea una app un rato, desde el sofá.
• Las apps nuevas quedan bloqueadas hasta que las apruebes.
• Nada sale de tu casa: el panel funciona en tu Wi-Fi, sin cuentas ni servidores.

PRIVACIDAD
• Sin publicidad, sin métricas y sin cuentas.
• Tu configuración se queda en la tele.

SERVICIO DE ACCESIBILIDAD (OPCIONAL)
En Google TV no se puede cambiar la pantalla de inicio predeterminada. Si lo activas, TV Launcher usa el servicio de accesibilidad para volver cuando pulsas el botón Inicio y para aplicar el control parental (saber qué app está abierta y taparla cuando no se puede usar). Solo recibe el nombre de la app que está delante: nunca lee lo que hay en pantalla y nada sale de la tele.
```

### English (en-US)

**Name**: `TV Launcher`

**Short description**:

> A home screen for your TV with no ads or tracking, and parental control by phone

**Full description**:

```
TV Launcher is a clean, fast home screen for Google TV and Android TV. No ads, no tracking, and a parental control you manage from your phone.

YOUR TV, YOUR WAY
• All your apps in a clear grid, with no ads or recommendations you didn't ask for.
• Ten styles to choose from (Night, Aurora, Cinema, Pixel, Zen…), each with its own background, colors and cards.
• Widgets: weather, world clocks, news, notes, countdown, and network and system status.
• Hide the apps you don't use and arrange the rest as you like.
• Content rows: "Continue watching" and what's new from compatible apps, right on the home screen.
• A welcome wizard gets your TV ready in a couple of minutes.

PARENTAL CONTROL WITHOUT A PIN
Kids end up guessing any PIN. That's why TV Launcher's parental control is managed only from your phone:
• Scan the QR code on the TV to open a panel on your home network, with nothing to install.
• Choose which apps can be opened, set schedules and time limits.
• Lock the TV right away or unlock an app for a while, from the couch.
• New apps stay blocked until you approve them.
• Nothing leaves your home: the panel runs on your Wi-Fi, with no accounts or servers.

PRIVACY
• No ads, no tracking and no accounts.
• Your settings stay on the TV.

ACCESSIBILITY SERVICE (OPTIONAL)
Google TV doesn't let you change the default home screen. If you turn it on, TV Launcher uses the accessibility service to come back when you press the Home button and to apply the parental control (knowing which app is open and covering it when it can't be used). It only receives the name of the app in front: it never reads what's on screen and nothing leaves the TV.
```

## Contenido de la aplicación (respuestas)

- **Política de privacidad:** la URL de arriba.
- **Anuncios:** No contiene anuncios.
- **Acceso a la aplicación:** Toda la funcionalidad está disponible sin acceso especial (no hay
  inicio de sesión; el panel se vincula con un código que muestra la tele).
- **Clasificación de contenido (IARC):** categoría *Utilidades, productividad, comunicación u
  otros*. No hay violencia, sexo, lenguaje, drogas ni apuestas. Los usuarios no interactúan
  entre sí ni comparten contenido, no se comparte la ubicación y no hay compras. Resultado
  esperado: PEGI 3 / Todos.
- **Público objetivo:** 18 años o más. La app la configura un adulto (el control parental lo
  maneja el adulto desde su móvil), así que no está dirigida a niños y no entra en el programa
  de Familias. «¿Puede atraer a niños sin querer?»: No.
- **Apps de noticias:** No. **Apps gubernamentales:** No. **Funciones financieras:** Ninguna.
  **Salud:** No. **ID de publicidad:** No se usa.
- **Estado de comerciante (UE):** según cómo esté dada de alta la cuenta (Estudio Fenix
  Software es una organización: normalmente *comerciante*).

### Seguridad de los datos

- ¿Recoge o comparte datos de usuario? **Sí**, solo esto:
  - **Ubicación → Ubicación aproximada:** recogida, **no compartida**, tratada **de forma
    efímera**, **opcional** (widget del tiempo), para **funcionalidad de la aplicación**. Son las
    coordenadas de la ciudad que eliges, que se envían a Open-Meteo para pedir el tiempo.
- No se declara nada más: la lista de apps, el uso y las reglas del control parental se quedan
  en la tele, y el panel los muestra a tu móvil dentro de tu red de casa (no van al desarrollador
  ni a terceros).
- ¿Datos cifrados en tránsito? **Sí** (HTTPS).
- ¿Se pueden eliminar los datos? No se guardan datos fuera de la tele: borrar los datos de la app
  lo elimina todo.

### Declaración del servicio de accesibilidad

- ¿Es una herramienta de accesibilidad (`isAccessibilityTool`)? **No.**
- Uso: pantalla de inicio y control parental. Texto propuesto:

  > TV Launcher is a home screen (launcher) for Android TV / Google TV with parental control.
  > Google TV doesn't let users change the default home app, so the optional accessibility
  > service receives TYPE_WINDOW_STATE_CHANGED events (package and class name only,
  > canRetrieveWindowContent=false) to (1) bring TV Launcher back when the user presses Home and
  > the TV's original home screen opens, and (2) apply the parental control the parent sets up
  > from their phone: know which app is in front, cover it with a block screen when it isn't
  > allowed and count minutes of use per app. It never reads screen content, performs no
  > gestures or actions on other apps, and no data leaves the device. Before the user goes to
  > the system settings, the app shows a prominent disclosure explaining this and asks for
  > consent ("Accept and continue").

- **Vídeo** (lo pide Google, en YouTube como «oculto»): abrir la app → *Ajustes → Puesta a
  punto* → el paso del botón Inicio → se ve el aviso destacado → «Aceptar y continuar» → ajustes
  de accesibilidad de la tele → activar TV Launcher → pulsar Inicio y ver que vuelve TV Launcher
  → abrir una app bloqueada y ver la pantalla de bloqueo. Se puede grabar en el emulador con
  `adb shell screenrecord`.

## Cobertura: Android TV

En *Prueba y publica → Configuración avanzada → Tipos de dispositivo*, añade **Android TV** y
acepta su revisión de calidad. Google revisa a mano las apps de TV (navegación con mando, banner,
sin necesidad de pantalla táctil). La variante `play` ya pide `android.software.leanback`, así que
Play solo la ofrece a teles.
