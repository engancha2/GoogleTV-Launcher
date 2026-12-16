# API de la galería de templates

Este documento es el contrato entre el launcher y la web donde la comunidad sube sus templates.
Tiene dos partes:

1. **Lo que el launcher ya usa (v1, estable):** un catálogo JSON, un `.zip` por template y una
   imagen de vista previa.
2. **Lo que tendrá que hacer la web (propuesta):** subir, moderar y versionar templates.

> La parte 1 se puede servir hoy mismo como **archivos estáticos**. `python tools/build_catalog.py`
> genera `templates.json`, los `.zip` y las vistas previas a partir de una carpeta de templates.
> Basta con subir esa carpeta a cualquier hosting para tener la galería funcionando mientras se
> construye la web.

---

## 1. Lo que consume el launcher

### URL del catálogo

Por defecto es `https://mappscreen.com/launcher/api/v1/templates`. Se cambia en
`gradle.properties` (`catalogUrl=…`) al compilar, o en la app desde **Opciones del launcher →
URL del catálogo de templates**.

Las builds release **solo aceptan HTTPS**. Las de debug también aceptan HTTP, para hacer pruebas
locales (por ejemplo `http://10.0.2.2:8000/templates.json` desde el emulador).

### `GET {catalogUrl}`

Cabeceras que envía el launcher:

| Cabecera | Ejemplo | Uso |
|---|---|---|
| `User-Agent` | `TvLauncher/0.1.0` | Versión de la app |
| `X-Template-Format` | `1` | Formato máximo que entiende. El servidor puede ocultar los templates de formato superior |

Respuesta `200`, `application/json`, como máximo 4 MB:

```json
{
  "format": 1,
  "templates": [
    {
      "id": "neon",
      "name": { "en": "Neon", "es": "Neón" },
      "author": "Community example",
      "version": "1.0.0",
      "description": { "en": "…", "es": "…" },
      "format": 1,
      "download": "neon-1.0.0.zip",
      "sha256": "96849bf7f2ce7bac02eb27ac0203f590731c3bf88596227bc2fa4fd20c4ad956",
      "size": 151338,
      "preview": "previews/neon.png"
    }
  ]
}
```

| Campo | Obligatorio | Notas |
|---|---|---|
| `id` | sí | El mismo que el `id` del `template.json`. Si ya está instalado, el launcher lo reemplaza |
| `download` | sí | URL del `.zip`, absoluta o relativa a la URL del catálogo. Máximo 25 MB |
| `name`, `description` | no | Texto o mapa de idiomas (`{"es": "…", "en": "…"}`) |
| `author`, `version` | no | Si `version` es mayor que la instalada, la app muestra «Actualización disponible» |
| `format` | no (1) | Si es mayor que el soportado, la app avisa y no lo instala |
| `sha256` | **recomendado** | Hash del `.zip` en minúsculas. Si no coincide, la instalación falla |
| `size` | no | En bytes |
| `preview` | no | Imagen PNG, JPG o WebP de 16:9 (480×270 o 960×540), como máximo 3 MB |

Se admiten redirecciones (hasta 5, por ejemplo hacia un CDN). Los campos desconocidos se ignoran,
así que el servidor puede añadir más, como `downloads`, `rating` o `tags`, sin romper versiones
antiguas.

### `GET {download}`

Devuelve el `.zip` del template (`application/zip`). Se recomienda servirlo con un nombre
**inmutable por versión** (`neon-1.0.0.zip`) y caché larga.

---

## 2. Lo que tendrá que hacer la web (propuesta)

### Validación al subir (obligatoria en el servidor)

Son las mismas reglas que aplica el launcher (en `TemplateManager.kt` y
`tools/build_catalog.py`), para rechazar los templates rotos antes de publicarlos:

1. El `.zip` pesa como máximo 25 MB, tiene como máximo 300 archivos y ninguno pasa de 12 MB.
2. Ninguna ruta es absoluta, contiene `..` o lleva `:` (protección contra *zip slip*).
3. Solo se admiten `.json .png .jpg .jpeg .webp .ttf .otf .txt .md`.
4. Hay un `template.json` en la raíz o en una única carpeta, que cumple
   [`schema/template.schema.json`](../schema/template.schema.json).
5. `id` cumple `^[a-z0-9][a-z0-9._-]{0,63}$` y no es el de un template incluido en la app
   (`noche`, `cine`, `lateral`, `zen`, `pixel`, `terminal`, `aurora`, `pop`, `arcade` ni `estante`).
6. **Cada `id` pertenece a la cuenta que lo publicó primero.** Una nueva subida con el mismo `id`
   tiene que venir del mismo autor y con una `version` mayor.
7. Existen los archivos que se referencian (`preview`, `style.background.image` y las fuentes
   `.ttf`/`.otf` de `style.font` y `style.displayFont`).
8. El servidor calcula `sha256` y `size`; nunca se fía de lo que diga el cliente.
9. Se recomienda un filtro de imágenes inapropiadas y moderación manual antes de publicar.

### Endpoints sugeridos

| Método y ruta | Quién | Qué hace |
|---|---|---|
| `GET /api/v1/templates` | público | El catálogo de la sección 1, solo con los templates aprobados (el launcher solo usa este) |
| `GET /api/v1/templates/{id}` | público | Ficha con versiones, autor, capturas y descargas |
| `POST /api/v1/templates` | usuario registrado | Sube un `.zip` (multipart), valida y lo deja en estado `pending` |
| `POST /api/v1/templates/{id}/versions` | autor | Sube una nueva versión |
| `POST /api/v1/templates/{id}/report` | público | Denunciar un template |
| `PATCH /api/v1/admin/templates/{id}` | moderador | `approved`, `rejected` (con motivo) o `hidden` |

Estados: `pending` → `approved` | `rejected`, y `approved` → `hidden`.

### Ideas para más adelante

- Contar descargas: el launcher puede llamar a `download` con `?src=app`.
- Votos y destacados, añadiendo campos al catálogo (la app ya ignora lo que no conoce).
- Una vista previa web del template generada a partir del JSON: el ángulo de los degradados ya
  sigue el convenio de CSS para que sea fácil.
- Un editor visual de templates en la web que exporte el `.zip`.
