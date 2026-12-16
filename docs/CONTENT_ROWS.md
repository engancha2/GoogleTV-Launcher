# Filas de contenido para TV Launcher (versión 1)

Acuerdo abierto para que **cualquier app** muestre filas de contenido en la pantalla de inicio de
TV Launcher: «Continuar viendo», «Siguiente episodio», «Novedades», «Sugerencias»… La primera app
en implementarlo es AMET (`tv.amet.video`).

Por qué no usamos los canales de Android TV (`TvProvider`): un launcher de terceros no puede leer
los canales de otras apps (hace falta `ACCESS_ALL_EPG_DATA`, que es de sistema) y Google TV ya no
los muestra.

La idea: la app sirve sus propias filas e imágenes con su sesión. El launcher nunca ve
direcciones de servidores, cuentas ni claves.

## 1. Descubrimiento

La app declara un `ContentProvider` exportado con este intent-filter:

```xml
<provider
    android:name=".launcher.ContentRowsProvider"
    android:authorities="${applicationId}.contentrows"
    android:exported="true">
    <intent-filter>
        <action android:name="com.mappscreen.tvlauncher.action.CONTENT_ROWS" />
    </intent-filter>
    <meta-data android:name="com.mappscreen.tvlauncher.content_rows.version" android:value="1" />
</provider>
```

El launcher los encuentra con
`packageManager.queryIntentContentProviders(Intent("com.mappscreen.tvlauncher.action.CONTENT_ROWS"), PackageManager.GET_META_DATA)`
(API 19+). En Android 11+ el launcher declara esa acción en `<queries>`.

## 2. `content://<authority>/rows`

Una fila por registro, en el orden en que se muestran. **Como mucho 10 filas.**

| Columna | Tipo | Obligatoria | Qué es |
|---|---|---|---|
| `id` | String | sí | Identificador estable de la fila (`continue`, `nextup`, `latest_movies`…) |
| `title` | String | sí | Título ya traducido al idioma de la app («Continuar viendo») |
| `style` | String | sí | `poster` (2:3) o `landscape` (16:9) |

## 3. `content://<authority>/rows/<id>/items`

**Como mucho 20 elementos por fila.**

| Columna | Tipo | Obligatoria | Qué es |
|---|---|---|---|
| `id` | String | sí | Identificador del elemento |
| `title` | String | sí | «El viaje», «Dune» |
| `subtitle` | String | no | «T2 · E5», «2021»… (vacío o null si no hay) |
| `image` | String | sí | URI `content://<misma authority>/…` de la imagen, con la forma de `style` |
| `backdrop` | String | no | URI `content://<misma authority>/…` de una imagen 16:9 grande, para el fondo o el hero cuando el elemento tiene el foco |
| `progress` | Float | no | De 0 a 1 (barra de «Continuar viendo»), o null |
| `intent` | String | sí | `Intent.toUri(Intent.URI_INTENT_SCHEME)` que abre o reproduce el elemento |

- Las columnas que el launcher no conoce se ignoran. Las opcionales pueden no existir en el
  cursor.
- Imágenes: el launcher las abre con `contentResolver.openInputStream(uri)`, así que la app
  implementa `openFile` u `openTypedAssetFile` (por ejemplo, con una tubería). El launcher puede
  añadir `?w=<ancho en píxeles>` para pedir un tamaño; la app puede ignorarlo. Formatos: PNG,
  JPEG o WebP. Tamaños recomendados: póster de 400 px de ancho y 16:9 de 640 px (fondo de 1920 px).
- Si la app no tiene nada que mostrar (sesión sin abrir, opción apagada por el usuario…),
  devuelve un cursor vacío y el launcher no muestra nada.

## 4. Cambios

La app llama a `contentResolver.notifyChange(content://<authority>/rows, null)` cuando cambia
algo (por ejemplo, al terminar un episodio). El launcher se registra con un `ContentObserver`
(`notifyForDescendants = true`) y recarga, como mucho una vez cada pocos segundos. Además
recarga al volver a la pantalla de inicio.

## 5. Seguridad y privacidad

- **El launcher:**
  - Solo abre intents cuyo paquete (`intent.package` o `component.packageName`) sea el de la app
    del provider.
  - Quita las banderas `FLAG_GRANT_*` y el selector, y añade `FLAG_ACTIVITY_NEW_TASK`.
  - Solo abre imágenes de la misma authority.
  - Consulta en segundo plano con límite de tiempo; si una app falla o tarda, la ignora.
  - **Control parental de TV Launcher:** las filas de una app bloqueada, nueva o sin tiempo no se
    muestran. Abrir un elemento pasa por las mismas reglas que abrir la app.
- **La app** (recomendado):
  - Tiene un interruptor «Mostrar en la pantalla de inicio de la tele», encendido por defecto.
  - Nunca devuelve contenido para adultos.
  - Protege el provider de una de estas dos formas, para que una app cualquiera no pueda leer lo
    que ve la familia:
    - **Permiso propio** (preferido): `android:readPermission` del provider apunta a un permiso
      `dangerous` que define la app (AMET: `tv.amet.permission.READ_HOME_FEED`). TV Launcher lo
      declara en su `<uses-permission>` y lo pide con `requestPermissions` la primera vez que
      encuentra el provider. El usuario ve una sola vez «¿Permitir a TV Launcher ver tu
      contenido de AMET?». Para que el launcher pueda pedir un permiso nuevo hay que añadirlo a su
      manifiesto: avisa al publicarlo. En Android 5.1 (API 22) los permisos se conceden al
      instalar, así que la app con el provider se instala antes que el launcher.
    - **Sin permiso**: responde solo si `getCallingPackage()` es una pantalla de inicio (tiene una
      actividad con `CATEGORY_HOME`).
  - Las imágenes y el contenido salen del perfil que usa la app en ese momento, con su control
    parental y sus bibliotecas restringidas.

### Ejemplo: AMET (desde 0.3.14)

Hoy (diciembre de 2026) AMET se distribuye a sus usuarios como **`tv.amet.video.debug`**
(desde new.amet.tv/apk/video, 0.3.15 o superior): authority `tv.amet.video.debug.launcher`,
permiso `tv.amet.permission.READ_HOME_FEED_DEBUG` e intents con
`package=tv.amet.video.debug`. Cuando salga en Google Play será **`tv.amet.video`**, con los
nombres de abajo. TV Launcher declara los dos permisos.


- **Provider:** authority `tv.amet.video.launcher` (`tv.amet.video.debug.launcher` en debug),
  con `readPermission="tv.amet.permission.READ_HOME_FEED"` (dangerous). TV Launcher lo declara
  en su manifiesto y lo pide la primera vez que encuentra el provider.
- **Filas:**
  - `continue`: «Continuar viendo», `landscape`, con `progress`.
  - `nextup`: «Siguiente», `landscape`.
  - `latest`: «Novedades», `poster`.
- **Imágenes:** `content://tv.amet.video.launcher/image/{itemId}/{poster|backdrop|logo|thumb}?w=…`.
  La app las pide a su servidor con su sesión y las guarda en caché.
- **`intent` de cada elemento:** enlaces profundos de AMET con `ACTION_VIEW` y
  `package=tv.amet.video`.
  - `amet://play/{itemId}` reproduce retomando; con `?start=0` empieza de cero. Es el de
    «Continuar viendo» y «Siguiente».
  - `amet://item/{itemId}` abre la ficha. Es el de «Novedades».
  - Si la app estaba cerrada o sin perfil, guarda la petición y la cumple al elegir perfil.
- **Actualización:**
  - La app guarda una foto del contenido y la renueva al abrir su inicio, al parar una
    reproducción y cada 30 minutos.
  - Si se consulta con más de 10 minutos, devuelve la que tiene y se renueva por detrás.
  - Al cambiar, `notifyChange(content://tv.amet.video.launcher/rows)`.

## 6. En TV Launcher

Las filas de cada app salen como una sección más de la pantalla de inicio, con el aspecto del
template: pósteres o tarjetas 16:9, barra de progreso y el título de la app. Los templates pueden
colocarlas con una sección `{ "type": "content" }`. Si un template no la tiene, el launcher las
pone después de la primera fila de apps. En *Ajustes* hay un interruptor por app para mostrar u
ocultar sus filas.

## Versiones

- **1** (16-12-2026): versión inicial, acordada entre TV Launcher y AMET.
