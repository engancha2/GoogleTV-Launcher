# Cómo crear un template (formato 1)

Un template cambia **el aspecto y la disposición** de la pantalla de inicio: colores, fondo,
fuentes, forma y tamaño de los tiles, y qué bloques aparecen y dónde (reloj, dock de favoritos,
cuadrícula, filas por categoría, barra lateral…).

Un template es **solo datos**: un `template.json` más imágenes y fuentes. No ejecuta código, así
que es seguro instalar templates de la comunidad.

![Template de la comunidad «Neon»](screenshots/home-neon-community.png)

## 1. Estructura

```
mi-template/
├─ template.json      ← obligatorio
├─ preview.png        ← miniatura 16:9 (recomendado 480×270 o 960×540)
├─ bg.jpg             ← imagen de fondo (opcional)
└─ fonts/MiFuente.ttf ← fuentes propias (opcional)
```

Se distribuye como `.zip`, con los archivos en la raíz o dentro de una única carpeta.

**Límites:** 25 MB en total, 12 MB por archivo y 300 archivos como máximo. Solo se admiten
`.json .png .jpg .jpeg .webp .ttf .otf .txt .md`, y el resto se ignora.

## 2. Sistema de medidas

Todos los tamaños se expresan en **unidades de un lienzo de 960 × 540**, que equivale más o menos
a dp en una TV 1080p. El launcher lo escala para que el template se vea igual en cualquier TV,
sea 720p, 1080p o 4K.

La zona segura recomendada es dejar unas **48 unidades a los lados y 27 arriba y abajo**, porque
muchas TVs recortan los bordes.

## 3. `template.json`

Con `"$schema": "https://mappscreen.com/launcher/schema/template-v1.json"` (o la ruta local
`schema/template.schema.json`), VS Code te autocompleta y valida el archivo.

```jsonc
{
  "format": 1,                       // versión del formato (obligatorio)
  "id": "mi-template",               // a-z 0-9 . _ -  (máx. 64). Único en la galería
  "name": { "en": "My theme", "es": "Mi tema" },   // texto o mapa de idiomas
  "version": "1.0.0",
  "author": "Tu nombre",
  "description": { "en": "…", "es": "…" },
  "preview": "preview.png",
  "style":  { … },
  "layout": { … }
}
```

Los ids de los templates incluidos (`noche`, `cine`, `lateral`, `zen`, `pixel`, `terminal`,
`aurora`, `pop`, `arcade` y `estante`) están reservados.

### Textos traducibles

Cualquier texto puede ser `"Hola"` o `{"es": "Hola", "en": "Hello", "pt-BR": "Olá"}`. Se usa
el idioma de la TV y, si no está disponible, el inglés.

### `style`

| Campo | Tipo | Por defecto | Notas |
|---|---|---|---|
| `font` | fuente | sistema | `sans-serif`, `sans-serif-light`, `sans-serif-thin`, `sans-serif-medium`, `sans-serif-black`, `sans-serif-condensed`, `serif`, `monospace`… o la ruta a un `.ttf`/`.otf` del zip |
| `displayFont` | fuente | = `font` | Para el reloj, el hero y los títulos |
| `textColor` | color | `#FFFFFF` | Colores en `#RGB`, `#ARGB`, `#RRGGBB` o `#AARRGGBB` |
| `secondaryTextColor` | color | texto al 65 % | Fecha, títulos de sección, pistas |
| `accentColor` | color | `#4F8CFF` | Modo mover y brillo inicial |
| `background` | color u objeto | degradado oscuro | Ver abajo |
| `glow` | bool u objeto | activado | Brillo de fondo que toma el color de la app enfocada |
| `tile` | objeto | ver abajo | Estilo base de los tiles |
| `textShadow` | objeto | ninguna | Sombra o resplandor en todos los textos: `{ "color", "x", "y", "radius" }`. Con `radius` 0 es una sombra dura; con `x` e `y` a 0 y un `radius`, un resplandor |
| `buttonRadius` | número | -1 (círculo) | Radio de las esquinas de los botones. 0 = cuadrados |

**`background`**

```json
{ "type": "gradient", "colors": ["#04060B", "#0B1322"], "angle": 180 }
{ "type": "color", "color": "#101010" }
{ "type": "image", "image": "bg.jpg", "color": "#000000", "dim": 0.3 }
{ "type": "image", "image": "bg.png", "pixelated": true }
```

`angle` sigue el convenio de CSS: 180 va de arriba abajo y 90 de izquierda a derecha. Puedes
usar hasta 8 colores. `dim` (de 0 a 1) oscurece la imagen para que el texto se lea mejor.
Con `pixelated` la imagen se amplía sin suavizar, a un número entero de veces: para pixel art basta
una imagen pequeña (por ejemplo 240×135, que en una TV 1080p se amplía ×8).

**`glow`**: `{ "enabled": true, "opacity": 0.35, "x": 0.5, "y": 0.0, "radius": 0.85 }`. `x` e `y`
son la posición del centro como fracción de la pantalla, y `radius` es una fracción del ancho.

**`tile`**

| Campo | Por defecto | Rango | Notas |
|---|---|---|---|
| `shape` | `banner` | `banner` · `icon` · `circle` | `banner` usa el banner TV (16:9) de la app; `icon`, el icono sobre un fondo |
| `width` / `height` | 160 / 90 | 32–640 / 32–400 | En las cuadrículas se usan como proporción (el ancho se ajusta a las columnas) |
| `cornerRadius` | 10 | 0–320 | |
| `spacing` | 18 | 0–120 | Separación entre tiles |
| `background` | `#1FFFFFFF` | color o `"auto"` | `auto` = tono oscuro del color de cada app |
| `iconSize` | 48 | 12–256 | Para apps sin banner y para las formas `icon`/`circle` |
| `label` | `focused` | `always` · `focused` · `never` | Nombre de la app bajo el tile |
| `labelSize` / `labelColor` | 13 / texto | | |
| `focus.scale` | 1.12 | 1–1.5 | Zoom al enfocar |
| `focus.borderColor` / `focus.borderWidth` | blanco / 3 | 0–12 | Borde al enfocar |
| `focus.glow` | true | | Halo del color de la app detrás del tile |
| `focus.shine` | false | | Reflejo de luz suave sobre el tile enfocado |
| `border` | ninguno | `width` 0–12 | Borde siempre visible: `{ "color": "#111111", "width": 3 }`. Al enfocar lo sustituye el de `focus` |
| `shadow` | ninguna | `x`, `y` -40–40 | Sombra sólida detrás del tile (estilo cómic o pixel art): `{ "color", "x", "y" }`, o `true` (negra, 5 abajo y a la derecha). Al enfocar se separa un poco más |
| `pixelate` | 0 | 0–32 | Pixela el banner y el icono de cada app. Es el tamaño de cada píxel en unidades del lienzo. Ojo: con bloques grandes los logos dejan de leerse (por eso el template Pixel incluido no lo usa) |
| `tint` | ninguno | color o `none` | Pinta el banner y el icono en tonos de un solo color (monocromo), como un monitor de fósforo |

### `layout`

```jsonc
{
  "padding": [48, 27, 48, 27],   // [izq, arriba, der, abajo]; también [h, v], un número o {left, top…}
  "spacing": 20,                 // separación vertical entre secciones
  "sidebar": { … },              // opcional: panel lateral
  "sections": [ … ]              // bloques de arriba abajo (hacen scroll si no caben)
}
```

**`sidebar`**: `{ "width": 250, "background": "#59020617", "position": "start" | "end", "padding": […], "sections": [ … ] }`

### Secciones

| `type` | Para qué | Campos |
|---|---|---|
| `header` | Reloj y fecha a la izquierda, botones a la derecha | `clock`, `date`, `clockSize` (30), `buttons` |
| `clock` | Reloj grande | `size` (96), `date`, `dateSize` (18), `align`, `light` |
| `hero` | Nombre grande (y arte) de la app enfocada | `height` (150), `nameSize` (36), `hint`, `art`, y los de abajo |
| `widgets` | Dónde aparecen los widgets que activa el usuario | `showTitle` (false), `title`, `titleSize` |
| `content` | Filas de otras apps: «Continuar viendo», «Novedades»… | `titleSize` (15) |
| `apps` | Una fila, cuadrícula o lista de apps | ver abajo |
| `buttons` | Botones redondos | `buttons`, `align`, `orientation` (`horizontal`/`vertical`) |
| `spacer` | Espacio vacío | `height` |
| `text` | Texto fijo | `text`, `size`, `color`, `align`, `displayFont`, `blink` (parpadea entero), `cursor` (cursor parpadeante al final: `true` = bloque, o hasta 2 caracteres como `"_"`) |

`align` admite `start`, `center` o `end`. `buttons` es una lista con cualquiera de estos valores:
`inputs` (entradas HDMI; solo aparece si la TV tiene), `templates`, `widgets`, `launcher`
(opciones del launcher) y `settings` (ajustes del sistema).

**`hero`**: además de lo anterior admite:

| Campo | Por defecto | Notas |
|---|---|---|
| `artAlign` | `end` | `end`: el arte a la derecha del nombre. `top`: el arte encima, tan ancho como la columna |
| `align` | `start` | Alineación del nombre |
| `backdrop` | false | Copia desenfocada del arte detrás de todo el hero, que se funde con el fondo por abajo |
| `bleed` | false | El hero llega hasta los bordes de la pantalla, sin el `padding` del layout |
| `artRadius` | 12 | Radio de las esquinas del arte |
| `artBorder` | ninguno | `{ "color", "width" }` |
| `pixelate` | 0 | Pixela el arte, igual que `tile.pixelate` |
| `content` | false | Las filas de contenido se ven dentro del arte, como en una pantalla, en vez de como una sección más. Ver `content` abajo. Necesita `art` |
| `widgets` | false | Lo mismo con los widgets: se ven dentro del arte, después de las filas. Necesita `art` |

**`widgets`**: los widgets (tiempo, reloj mundial, sistema, red, noticias, nota y cuenta atrás)
los activa cada usuario en el launcher. El template solo decide dónde van. Si no incluye una
sección `widgets` (ni un `hero` con `"widgets": true`), aparecen después de su primera sección
`apps`, o al final si no tiene ninguna.
Se dibujan con el estilo del template: fondo, borde, esquinas y fuentes de los tiles.

**`content`**: las filas que publican otras apps, como AMET («Continuar viendo», «Siguiente»,
«Novedades»; ver [CONTENT_ROWS.md](CONTENT_ROWS.md)). El template solo decide dónde van. Si no
incluye una sección `content`, aparecen justo después de su primera sección `apps`. Las
tarjetas son pósteres o 16:9 según la fila, con las esquinas, el borde y el zoom al enfocar de
`style.tile` y la barra de progreso del color de acento. Al enfocar una tarjeta, su imagen llena
el fondo de la pantalla.

Si el layout está dibujado a medida del fondo (como Arcade, con la máquina pintada en la imagen),
una sección más descuadraría todo. Para eso está `"content": true` en el `hero`: las filas se
ven dentro de su arte, como en la pantalla de la máquina. Mientras el foco está en otra parte se
ve el arte, con una franja abajo que anuncia la primera fila y la flecha que lleva a ellas
(◀ si las apps están en una barra lateral a la derecha, ▶ si está a la izquierda, ▲ sin barra
lateral). Al llegar con las flechas, las filas tapan el arte, se desplazan dentro de él con la
imagen de la tarjeta enfocada de fondo, y el nombre del hero muestra el título enfocado. Al
salir, vuelve el arte. Un template con este `hero` no necesita sección `content`.

Con `"widgets": true` en el mismo `hero`, los widgets también van dentro de la pantalla,
después de las filas (y la franja dice «Widgets» si no hay filas). Así un template de
composición fija tampoco necesita sección `widgets`.

**`apps`**

| Campo | Por defecto | Notas |
|---|---|---|
| `source` | `all` | `favorites`, `all`, `others` (todas menos las favoritas) o `category:games,video,…` |
| `display` | `row` | `row` (fila con scroll), `grid` (cuadrícula), `list` (lista con icono y nombre, ideal para barras laterales) o `wheel` (rueda vertical tipo máquina arcade: la app enfocada en el centro y las demás en arco; da la vuelta cuando hay más de 7) |
| `height` | 440 | Solo para `wheel`: su altura (120–540) |
| `columns` | 5 | Solo para `grid` (1–12) |
| `title` / `showTitle` / `titleSize` | automático / true / 16 | |
| `max` | 0 (sin límite) | |
| `align` | `start` | |
| `hideIfEmpty` | true | |
| `tile` | estilo base | Puedes sobrescribir cualquier campo de `style.tile` solo para esta sección |

Las categorías disponibles son `games`, `video`, `music`, `photos`, `social`, `news`, `maps`,
`productivity` y `other`. Salen de la categoría que declara cada app, y de una lista de apps
conocidas como Netflix, YouTube o Spotify.

### Efectos retro

Los templates **Pixel** y **Terminal** combinan estas opciones. Un ejemplo de pixel art:

```json
"style": {
  "font": "fonts/mi-fuente-pixel.ttf",
  "textShadow": { "color": "#1B1036", "x": 2, "y": 2, "radius": 0 },
  "buttonRadius": 0,
  "background": { "type": "image", "image": "bg.png", "pixelated": true },
  "tile": {
    "cornerRadius": 0,
    "pixelate": 4,
    "border": { "color": "#1B1036", "width": 2 },
    "shadow": { "color": "#B31B1036", "x": 5, "y": 5 }
  }
}
```

Y un monitor de fósforo verde: `"tint": "#4DFF7C"` en el tile y un resplandor en los textos con
`"textShadow": { "color": "#AA33FF66", "x": 0, "y": 0, "radius": 5 }`.

Para que una fuente pixelada se vea nítida, usa tamaños proporcionales a su rejilla. Por ejemplo,
con una fuente de 10 píxeles por em, los tamaños 10, 15, 20 o 30 caen en píxeles enteros en 1080p.

### Garantías para quien crea templates

- Los valores fuera de rango se ajustan al límite más cercano y los colores mal escritos usan el
  valor por defecto.
- Las secciones y los campos que el launcher no conoce **se ignoran**, así que un template hecho
  para una versión nueva sigue abriéndose en una antigua.
- Si un template falla al dibujarse, el launcher vuelve al predeterminado y avisa.
- El usuario siempre puede abrir el menú del launcher con el botón MENÚ del mando o manteniendo
  pulsado OK sobre cualquier app, aunque tu template no tenga botones.

## 4. Probar mientras lo diseñas

Con la TV o el emulador conectados por ADB:

```sh
# Copia la carpeta (o el .zip) en la carpeta de importación del launcher…
adb push mi-template /sdcard/Android/data/com.mappscreen.tvlauncher/files/import/
# …y vuelve al inicio: se instala y se aplica solo (si hay errores, sale un aviso).
adb shell am start -n com.mappscreen.tvlauncher/.home.HomeActivity
```

En las **builds de debug** también puedes cambiar de template sin tocar el mando:
`adb shell am start -n com.mappscreen.tvlauncher/.home.HomeActivity --es template mi-template`.

Para validar sin TV, usa `python tools/build_catalog.py <carpeta-con-templates> <salida>`, que
aplica las mismas reglas que el launcher.

## 5. Publicar

Comprime la carpeta en `.zip` (o deja que lo haga `tools/build_catalog.py`) y súbela a la galería
de la comunidad. El funcionamiento de la galería está en [API.md](API.md).

Mira los ejemplos: los 10 templates incluidos están en `app/src/main/assets/templates/` y el
template de comunidad de ejemplo en `examples/templates/neon/`. Los fondos de Pixel, Terminal,
Aurora y Pop se generan con `tools/make_skin_assets.py`, y la fuente pixelada «Pixelada» con
`tools/make_pixel_font.py`, por si quieres partir de ellos.
