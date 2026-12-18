# Actualizaciones automáticas

TV Launcher se actualiza solo desde los **Releases** de
[github.com/engancha2/GoogleTV-Launcher](https://github.com/engancha2/GoogleTV-Launcher/releases).

## Cómo funciona en la tele

1. Dos minutos después de arrancar, y luego cada 6 horas, consulta
   `https://api.github.com/repos/engancha2/GoogleTV-Launcher/releases/latest`. El repositorio se
   puede cambiar al compilar con `-PupdateRepo=dueño/repo`; vacío desactiva las actualizaciones.
2. Si la etiqueta del release (`v0.3.0`) es más nueva que la versión instalada, descarga el
   primer `.apk` del release (60 MB como máximo).
3. Comprueba que el APK es de TV Launcher (`com.mappscreen.tvlauncher`) y de una versión
   superior. **La firma la comprueba Android:** solo instala una actualización firmada con la
   misma clave que la app instalada.
4. Lo instala con `PackageInstaller` cuando nadie está en la pantalla de inicio o cuando la tele
   pasa a reposo, para no cerrar el launcher delante de nadie.
   - En **Android 12 o superior** se instala sin preguntar. Basta con haber activado una vez
     «Instalar apps desconocidas» para TV Launcher: *Ajustes → Actualizaciones → Permitir que se
     actualice sola*, o el paso de *Puesta a punto*.
   - En versiones anteriores, como muchos Fire TV, Android muestra la confirmación «Instalar» en
     cada actualización.
5. En *Ajustes → Actualizaciones* se ve la versión instalada y el estado, se puede buscar o
   instalar a mano y desactivar las actualizaciones automáticas.

## Publicar una versión (desde el PC de desarrollo)

Requisitos: la clave de publicación (`keystore.properties` en la raíz, que apunta a
`C:\Users\Xavi\TVLauncher-clave\tvlauncher.jks`; nunca va en git) y `gh` con sesión iniciada.

```powershell
tools\release.ps1 -Version 0.3.0 -Notes "Qué cambia en esta versión"
```

El script sube la versión en `version.properties` (y `versionCode` en 1), pasa los tests,
compila el APK firmado y el AAB de Google Play (los deja en `dist\`), hace commit y la etiqueta
`v0.3.0`, los sube a GitHub y crea el release con `TVLauncher-0.3.0.apk` adjunto. Las teles lo
instalan solas en unas horas. El AAB (`TVLauncher-0.3.0-play.aab`) se sube a mano en Play Console
([PLAY_STORE.md](PLAY_STORE.md)).

Solo la variante `github` se actualiza sola. La de Google Play no lleva el actualizador ni el
permiso de instalar paquetes, porque Google no deja que una app se actualice por su cuenta.

Para instalar la versión de GitHub en una tele nueva por ADB (Play Protect no la bloquea así):

```powershell
tools\install-tv.ps1 -Ip 192.168.1.50
```

**Guarda una copia de `C:\Users\Xavi\TVLauncher-clave\`** (la clave y su `keystore.properties`)
fuera de este PC. Sin ella no se puede publicar ninguna actualización que las teles acepten.

## Google Play

Si algún día se publica en Google Play, esa versión no puede actualizarse sola (Play no lo
permite): habría que compilarla sin el permiso `REQUEST_INSTALL_PACKAGES` y con `updateRepo`
vacío.
