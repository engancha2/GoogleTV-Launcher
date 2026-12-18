# TV Launcher

**Sin publicidad, sin métricas y con control parental desde el móvil.**

Launcher para **Android TV, Google TV y Fire TV** con **templates intercambiables**. Los
templates cambian los colores, el fondo, las fuentes y también la disposición de la pantalla de
inicio, y la comunidad puede crear y compartir los suyos.

| Noche (incluido) | Cine (incluido) |
|---|---|
| ![](docs/screenshots/home-noche.png) | ![](docs/screenshots/home-cine.png) |
| **Lateral (incluido)** | **Zen (incluido)** |
| ![](docs/screenshots/home-lateral.png) | ![](docs/screenshots/home-zen.png) |
| **Pixel (incluido)** | **Terminal (incluido)** |
| ![](docs/screenshots/home-pixel.jpg) | ![](docs/screenshots/home-terminal.png) |
| **Aurora (incluido)** | **Pop (incluido)** |
| ![](docs/screenshots/home-aurora.png) | ![](docs/screenshots/home-pop.png) |
| **Arcade (incluido)** | **Estante (incluido)** |
| ![](docs/screenshots/home-arcade.png) | ![](docs/screenshots/home-estante.png) |
| **Widgets en el inicio** | **Pantalla de widgets** |
| ![](docs/screenshots/home-widgets.png) | ![](docs/screenshots/widgets-screen.png) |
| **Neon (ejemplo de la comunidad)** | **Galería de templates** |
| ![](docs/screenshots/home-neon-community.png) | ![](docs/screenshots/templates-gallery.png) |
| **Asistente de bienvenida** | **Elige tu estilo, en directo** |
| ![](docs/screenshots/wizard-bienvenida.jpg) | ![](docs/screenshots/wizard-estilo.jpg) |
| **Control parental desde el móvil** | **Filas de contenido de otras apps** |
| ![](docs/screenshots/wizard-control-parental.jpg) | ![](docs/screenshots/inicio-filas-de-contenido.jpg) |
| **Ajustes en panel lateral** | **Puesta a punto** |
| ![](docs/screenshots/ajustes-panel.jpg) | ![](docs/screenshots/ajustes-puesta-a-punto.jpg) |

*Capturas tomadas en el emulador de Google TV (Android 16, 1080p) con apps de prueba. Las filas
de contenido son de la app de ejemplo CineMax (`tools/demo-apps`).*

## Qué hace

- **Pantalla de inicio por templates:** dock de favoritas, cuadrícula, filas por categoría (vídeo,
  juegos, música…), barra lateral, reloj grande y un *hero* con el nombre y el arte de la app
  enfocada. El fondo brilla con el color de la app enfocada.
- **Asistente de bienvenida** la primera vez (8 pasos con barra de progreso y ilustraciones):
  app de inicio, servicio de TV Launcher (con el aviso de qué hace, como pide Google Play),
  inicio automático en TCL, elegir template viéndolo en directo, ciudad del tiempo, control
  parental y los gestos del mando. Lo pendiente queda en **«Puesta a punto»**, con anillo de
  progreso y el aviso «Faltan N pasos».
- **Ajustes en un panel lateral de cristal** sobre la pantalla de inicio, con el color del
  template: secciones, interruptores, subpáginas que se deslizan, y el mismo panel para las
  opciones de cada app (mantener OK).
- **Filas de contenido de otras apps** («Continuar viendo», «Siguiente», «Novedades») con
  carátulas, barra de progreso y la imagen del elemento enfocado llenando el fondo. Lo publican
  las propias apps con un acuerdo abierto ([docs/CONTENT_ROWS.md](docs/CONTENT_ROWS.md)); AMET es
  la primera. Emby, Jellyfin y Plex, más adelante ([docs/MEDIA.md](docs/MEDIA.md)).
- **10 templates incluidos:** Noche, Cine, Lateral, Zen (claro), Pixel (pixel art 8-bit, con fuente
  pixelada propia), Terminal (monitor de fósforo verde), Aurora (aurora boreal), Pop (cómic),
  Arcade (máquina recreativa con rueda vertical de apps) y Estante (arte grande de la app enfocada
  de lado a lado, con dock e iconos con reflejo).
- **Widgets:** tiempo (Open-Meteo, sin clave), reloj mundial, sistema (memoria y almacenamiento),
  red (tipo de conexión e IP), noticias (cualquier feed RSS o Atom), nota y cuenta atrás. Se
  activan y ordenan en *Opciones del launcher → Widgets*, se configuran con OK y toman el estilo
  del template.
- **Efectos para templates:** iconos pixelados o monocromo, bordes y sombras sólidas en los tiles,
  sombra o resplandor en los textos, fondos de pixel art sin suavizado y textos o cursores que
  parpadean.
- **Templates de la comunidad:** se instalan desde una galería online, desde una URL, o copiando
  un `.zip` o una carpeta por ADB (pensado para quien los crea). Son solo datos (JSON, imágenes y
  fuentes) y se validan al instalar. Formato documentado en [docs/TEMPLATES.md](docs/TEMPLATES.md).
- **Organizar las apps** con el mando: mantén OK (o pulsa MENÚ) sobre una app para añadirla o
  quitarla de favoritos, **moverla**, ocultarla, ver su información o desinstalarla.
  ![](docs/screenshots/move-mode.png)
- **Control parental desde el móvil:** la tele sirve un panel web en el wifi de casa y el móvil se
  vincula con un QR. Desde el panel se bloquean apps, se pone un límite diario por app (p. ej.
  YouTube 30 min), un horario por día, tiempo extra, pausa, «bloquear todo ya», y se ve qué
  están viendo. En la tele no hay PIN: solo un móvil vinculado desbloquea. Las apps bloqueadas
  llevan un candado y las que tienen límite un reloj de arena. Detalles y API en
  [docs/PARENTAL.md](docs/PARENTAL.md).
- **Botón Home en Fire TV y Google TV:** un servicio de accesibilidad opcional devuelve al
  launcher cuando se abre el inicio original, y una pantalla de ayuda explica cada caso. El mismo
  servicio hace que el control parental se aplique también a las apps abiertas fuera del launcher.
- **Botones de apps del mando:** el botón de Netflix, YouTube, Prime Video o Disney+ puede abrir
  otra app (por ejemplo AMET) en *Ajustes → Mando a distancia*. Desde el launcher, el icono de cada
  app sigue abriendo la de siempre. No lee ni filtra las teclas del mando: el servicio de
  accesibilidad ve que esa app se abre desde fuera y pone la elegida encima.
- **Entradas HDMI y TV en directo** en las TVs que las tienen.
- **Ligero:** Kotlin sin librerías externas. El APK release pesa unos **350 KB**, con los 10
  templates incluidos. Solo usa red para la galería y, si se activa el control parental, para su
  panel (un servidor HTTP mínimo que solo atiende a la red local). Funciona desde Android 5.1
  (Fire TV Stick de 1ª generación).
- En **español e inglés**, y los templates pueden traer sus textos en cualquier idioma.

## Compilar e instalar

Necesitas JDK 17 o superior y el Android SDK con la plataforma 35.

Hay dos variantes: `github` (APK de los Releases, se actualiza sola) y `play` (Google Play, solo
teles y sin actualizador; ver [docs/PLAY_STORE.md](docs/PLAY_STORE.md)).

```sh
./gradlew assembleGithubDebug     # app/build/outputs/apk/github/debug/app-github-debug.apk
./gradlew testGithubDebugUnitTest testPlayDebugUnitTest
adb install -r app/build/outputs/apk/github/debug/app-github-debug.apk
```

Para publicar, crea `keystore.properties` (mira `app/build.gradle.kts`) y usa
`tools\release.ps1` ([docs/UPDATES.md](docs/UPDATES.md)): deja el APK de GitHub y el AAB de Play
en `dist\`. Para instalarla en una tele por ADB: `tools\install-tv.ps1 -Ip 192.168.1.50`.

### Hacer que el botón Home abra el launcher

| Dispositivo | Cómo |
|---|---|
| **Android TV** (Nvidia Shield, cajas Android) | Ajustes → Apps → App de inicio, o el botón «Elegir app de inicio» de *Opciones del launcher → Configurar botón Home* |
| **Google TV** (Chromecast, TVs Sony/TCL…) | No permite elegir la app de inicio. Opción A: activar el servicio de accesibilidad «TV Launcher · Botón Home». Opción B (sin parpadeo): desactivar el launcher original por ADB (comandos en la propia app; se puede deshacer) |
| **Fire TV** (Fire OS, basado en Android) | Activar el servicio de accesibilidad en Ajustes → Accesibilidad, o por ADB. Al pulsar Home se ve el inicio de Amazon un instante |

> **Aviso sobre Fire TV:** Amazon ha bloqueado varias veces los launchers alternativos con
> actualizaciones de Fire OS, así que la redirección puede dejar de funcionar en algún momento.
> Los Fire TV nuevos con **Vega OS** no son Android y no pueden usar este launcher.

## Estructura del proyecto

```
app/src/main/java/com/mappscreen/tvlauncher/
  home/        pantalla de inicio: render del template, tiles, filas, reloj, hero, fondo
  template/    modelo, parser (lenient y con límites) e instalador seguro de templates
  templates/   pantalla de templates, galería y cliente del catálogo
  apps/        lista de apps, favoritas, orden y ocultas
  setup/       pantalla de ayuda del botón Home
  homekey/     servicio de accesibilidad: botón Home en Fire TV y Google TV, y vigilancia de apps
  parental/    control parental: reglas, vigilancia, pantalla de bloqueo y pantalla de vinculación
  parental/panel/  servidor HTTP del panel web y su API
  widgets/     widgets (tiempo, relojes, sistema, red, noticias, nota, cuenta atrás) y su pantalla
  util/QrCode.kt   generador de códigos QR (sin librerías)
app/src/main/assets/templates/   templates incluidos (noche, cine, lateral, zen, pixel, terminal, aurora, pop, arcade, estante)
app/src/main/assets/panel/       el panel web del control parental (un solo index.html)
docs/          TEMPLATES.md (formato para creadores), API.md (contrato con la web),
               PARENTAL.md (control parental y API del panel), capturas
schema/        JSON Schema del template.json (autocompletado y validación en VS Code y en la web)
examples/      template de comunidad de ejemplo (neon) y catálogo generado
tools/         build_catalog.py (empaqueta y valida templates), make_skin_assets.py (fondos de Pixel,
               Terminal, Aurora y Pop), make_pixel_font.py (fuente «Pixelada»), demo-apps (apps falsas)
```

## Galería de la comunidad

El launcher lee un catálogo JSON cuyo formato está en [docs/API.md](docs/API.md). Para tenerlo
funcionando hoy sin backend:

```sh
python tools/build_catalog.py                  # examples/templates → examples/catalog
python -m http.server 8000 -d examples/catalog # prueba local (emulador: http://10.0.2.2:8000/templates.json)
```

La web con cuentas, subida y moderación es el siguiente paso. En `docs/API.md` están las reglas
de validación y los endpoints propuestos.

## Probar en el emulador

1. Crea un AVD de **Google TV** o **Android TV** (en el SDK Manager: *system-images;…;google-tv;x86_64*).
2. Instala apps de prueba con banners y categorías: `tools/demo-apps` (mira su README).
3. En las builds de debug puedes cambiar de template por ADB:
   `adb shell am start -n com.mappscreen.tvlauncher/.home.HomeActivity --es template cine`
   (otros extras: `--es catalog_url <url>`, `--ez open_templates true`, `--ez open_setup true`,
   `--es widgets weather,clocks,system`, `--ez open_widgets true`, `--ez open_parental true`).
4. Si el emulador no tiene internet (el tiempo y las noticias no cargan), suele ser el DNS:
   arráncalo con `-dns-server 8.8.8.8`.
5. Panel del control parental: el emulador está detrás de su propia red, así que redirige el
   puerto (`adb forward tcp:8642 tcp:8642`) y abre `http://localhost:8642/#pair=<código>` en el
   navegador del ordenador (el código sale en *Control parental → Vincular mi móvil*).

## Pendiente o por decidir

- El widget del tiempo usa Open-Meteo, que es gratis solo para uso no comercial. Si el launcher se
  distribuye con fines comerciales hay que contratar su plan o cambiar de proveedor.

- La web de la comunidad (subida, cuentas y moderación) y su dominio definitivo. La URL por
  defecto del catálogo, `https://mappscreen.com/launcher/api/v1/templates`, todavía no existe.
- El nombre y el icono definitivos de la app (ahora «TV Launcher», paquete `com.mappscreen.tvlauncher`).
- La licencia del proyecto.
- Probar en hardware real, sobre todo en Fire TV y en TVs con entradas HDMI. El control parental,
  además, con el móvil escaneando el QR de verdad y con YouTube y la búsqueda por voz de Google TV.
- Control parental: el panel solo funciona en el wifi de casa (HTTP sin cifrar dentro de la red
  local). Para controlar desde fuera de casa haría falta un servidor en internet.
- Más adelante: carpetas, salvapantallas, widgets (tiempo), ajustes por template y un editor
  visual de templates en la web.
