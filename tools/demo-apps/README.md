# Apps de prueba para el emulador

Son 12 apps falsas que no hacen nada. Sirven para ver el launcher como en una TV real: con
banners, apps de móvil sin banner y distintas categorías (vídeo, juegos, música, noticias…).
**No forman parte del launcher.**

```sh
cd tools/demo-apps
../../gradlew -p . assembleDebug
for f in $(find . -name "*.apk"); do adb install -r "$f"; done
```

**CineMax** además publica filas de contenido («Continuar viendo» y «Novedades», con carátulas
dibujadas al vuelo) según [docs/CONTENT_ROWS.md](../../docs/CONTENT_ROWS.md): sirve de ejemplo
para quien quiera implementarlo y para probar el launcher sin AMET
(`app/src/cinemax/java/com/example/demotv/RowsProvider.java`).

Para desinstalarlas: `adb shell pm list packages com.example.demotv | cut -d: -f2 | xargs -n1 adb uninstall`.

Necesita `local.properties` con `sdk.dir=…`, igual que el proyecto principal.
