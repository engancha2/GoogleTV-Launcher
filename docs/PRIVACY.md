# Política de privacidad de TV Launcher

*Última actualización: 18 de diciembre de 2026* · [English below](#privacy-policy-english)

TV Launcher (`com.mappscreen.tvlauncher`) es una pantalla de inicio para Android TV y Google TV.
La publica Estudio Fenix Software. Esta política explica qué datos usa la app y adónde van.

## Resumen

- **No hay publicidad, ni métricas, ni cuentas.** La app no incluye SDK de anuncios, de
  estadísticas ni de informes de errores.
- **Nosotros no recibimos ningún dato tuyo.** No tenemos servidores que guarden información
  de los usuarios.
- **Todo se guarda en la tele**: tu configuración, las apps ocultas, las reglas del control
  parental, los minutos de uso por app y los móviles vinculados.

## Qué datos usa la app y para qué

| Dato | Para qué | Dónde se queda |
|---|---|---|
| Lista de apps instaladas | Mostrarlas en el inicio y en el panel del control parental | En la tele |
| App que está abierta (servicio de accesibilidad, opcional) | Volver a TV Launcher al pulsar Inicio y aplicar el control parental | En la tele; solo se guardan los minutos de uso por app |
| Reglas y minutos de uso del control parental | Aplicar horarios, límites y bloqueos | En la tele |
| Móviles vinculados al panel | Permitir que solo tus móviles cambien el control parental | En la tele (un identificador aleatorio por móvil) |
| Ciudad del widget del tiempo (opcional) | Mostrar el tiempo | En la tele; ver «Servicios externos» |
| Contenido de otras apps («Continuar viendo», opcional) | Mostrar filas de contenido de apps compatibles | Se lee de esas apps en la tele y no se guarda |

### Servicio de accesibilidad

Si lo activas, TV Launcher usa la API de accesibilidad de Android **solo** para saber qué app
está delante (su nombre de paquete). Lo usa para dos cosas: volver a TV Launcher cuando pulsas
el botón Inicio en las teles que no dejan cambiar la pantalla de inicio, y aplicar el control
parental (tapar una app que no se puede usar y contar los minutos). **Nunca lee lo que hay en
pantalla** (`canRetrieveWindowContent=false`), no registra lo que escribes y nada de esto sale
de la tele. Es opcional y se puede desactivar en los ajustes de accesibilidad de la tele.

### Panel del control parental

El panel es una página web que sirve la propia tele **solo dentro de tu red de casa**. Rechaza
las conexiones que no vienen de la red local y solo atiende a los móviles que vinculas con el
código que aparece en la tele. Los datos del panel viajan de la tele a tu móvil por tu Wi-Fi;
no pasan por ningún servidor nuestro ni de terceros.

## Servicios externos

La app solo se conecta a internet para estas funciones, y únicamente cuando las usas:

- **Widget del tiempo** ([Open-Meteo](https://open-meteo.com/en/terms)): se envía el nombre de
  la ciudad que buscas y las coordenadas de la ciudad elegida (no la ubicación de la tele).
- **Widget de noticias**: se descargan las fuentes RSS que elijas (por ejemplo, BBC o El País).
- **Galería de estilos de la comunidad**: se descarga el catálogo de estilos desde
  `mappscreen.com`.
- **Versión de GitHub** (no la de Google Play): busca actualizaciones en GitHub.

Como en cualquier conexión a internet, esos servicios ven la dirección IP de tu red. La app
no envía identificadores del dispositivo ni de la cuenta.

## Niños

TV Launcher está pensado para que lo configure un adulto. El control parental lo maneja el
padre, la madre o el tutor desde su móvil. La app no recoge datos de los niños ni de nadie.

## Copias de seguridad

Si tienes activadas las copias de seguridad de Android, el sistema puede incluir la
configuración de TV Launcher en la copia de tu cuenta de Google. Esa copia la gestiona Google;
nosotros no tenemos acceso a ella.

## Borrar tus datos

Desinstala la app o borra sus datos (*Ajustes → Apps → TV Launcher → Borrar datos*) y todo lo
que guarda en la tele desaparece. No hay nada más que borrar: no guardamos datos tuyos.

## Cambios y contacto

Si esta política cambia, publicaremos la nueva versión en esta misma página. Para cualquier
pregunta, abre una incidencia en
[github.com/engancha2/GoogleTV-Launcher/issues](https://github.com/engancha2/GoogleTV-Launcher/issues).

---

## Privacy policy (English)

*Last updated: December 18, 2026*

TV Launcher (`com.mappscreen.tvlauncher`) is a home screen for Android TV and Google TV,
published by Estudio Fenix Software.

- **No ads, no analytics, no accounts.** The app contains no advertising, analytics or crash
  reporting SDKs, and we don't receive any of your data.
- **Everything stays on the TV**: settings, hidden apps, parental control rules, minutes of
  use per app and the phones you pair.
- **Accessibility service (optional):** used only to know which app is in front (its package
  name), to return to TV Launcher when you press Home and to apply the parental control. It
  never reads screen content and nothing leaves the TV. You can turn it off at any time.
- **Parental control panel:** a web page served by the TV on your home network only, for the
  phones you pair with the code shown on the TV. Nothing goes through our servers or anyone
  else's.
- **Internet**, only when you use these features: weather widget ([Open-Meteo](https://open-meteo.com/en/terms):
  the city you search and the chosen city's coordinates, not the TV's location), news widget
  (the RSS feeds you choose), community styles gallery (catalog from `mappscreen.com`), and the
  GitHub build's update check. Those services see your network's IP address, as with any
  connection. No device or account identifiers are sent.
- **Children:** the app is set up by an adult; parents manage the parental control from their
  phone. No data is collected from children or anyone else.
- **Backups:** if Android backup is on, the system may include TV Launcher's settings in your
  Google account backup, managed by Google. We have no access to it.
- **Deleting your data:** uninstall the app or clear its data and everything it stored on the
  TV is gone.
- **Contact:** [github.com/engancha2/GoogleTV-Launcher/issues](https://github.com/engancha2/GoogleTV-Launcher/issues).
