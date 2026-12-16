# Integración con apps y servidores multimedia

Objetivo: que la pantalla de inicio de TV Launcher muestre lo que hay en el servidor multimedia
de casa (AMET, Emby, Jellyfin, Plex):

- filas «Continuar viendo», «Siguiente episodio» y «Novedades», con barra de progreso,
- carátulas y fondos (el elemento enfocado puede llenar el fondo de la pantalla),
- al pulsar un elemento, se abre directamente en su app.

## Dos caminos

1. **Filas de contenido** ([CONTENT_ROWS.md](CONTENT_ROWS.md)): un acuerdo abierto en el que la
   propia app publica sus filas con un `ContentProvider`. No hace falta configurar nada en el
   launcher: si la app está instalada y con la sesión abierta, sus filas aparecen. **AMET**
   (`tv.amet.video`) es la primera en implementarlo, acordado con su sesión el 16-12-2026, y
   cualquier otra app puede hacerlo.
2. **Adaptadores de servidor** (más adelante), para apps que no implementan el acuerdo: el
   launcher se conecta a la API del servidor con su propia vinculación.

| Servidor | Vinculación | Continuar viendo | Siguiente | Novedades | Abrir |
|---|---|---|---|---|---|
| Jellyfin | Quick Connect (`/QuickConnect/Initiate`) | `/UserItems/Resume` | `/Shows/NextUp` | `/Items/Latest` | Intent a la app de Jellyfin |
| Emby | usuario y contraseña (`/Users/AuthenticateByName`) | `/Users/{id}/Items/Resume` | `/Shows/NextUp` | `/Users/{id}/Items/Latest` | Intent a la app de Emby |
| Plex | PIN de plex.tv (`/api/v2/pins`) | `/hubs/continueWatching` | (en el mismo hub) | `/library/recentlyAdded` | Intent a la app de Plex |

## Privacidad

Los datos de las filas no salen de la tele. Con el control parental activo, las filas de una app
bloqueada, nueva o sin tiempo no se muestran, y abrir un elemento pasa por las mismas reglas que
abrir la app.
