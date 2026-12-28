# Lector de Leo

App Android pequeña para leer noticias por RSS, con una pestaña por tema: Investigación, Literatura, IA y educación, India, Colombia, Rusia, China y Asia, Europa y mundo, y Español.

La lista completa de sitios está en [`Fuente.java`](app/java/io/github/loaizaleo/lector/Fuente.java). Los que no ofrecen RSS aparecen al final de su pestaña como enlace. Al tocar una noticia se abre el original en el navegador. La app todavía no traduce.

## Qué hace y qué no hace

- Pide un solo permiso: internet.
- Solo descarga noticias de las direcciones RSS de esa lista, siempre con HTTPS. Una pestaña no descarga nada hasta que la abres.
- No trae librerías de terceros, anuncios, cuentas ni estadísticas de uso, y quita de los enlaces las marcas de seguimiento `utm_`.
- No guarda ni envía datos personales. Como cualquier página que visitas, cada sitio ve la dirección IP desde la que te conectas.
- Solo funciona mientras está abierta.

`revisar.sh` comprueba los permisos, el código incluido y las direcciones en cada APK. Si aparece algo no previsto, la compilación falla.

## Archivos

- `app/`: el código y el diseño. `Descargador.java` es la única parte que usa internet.
- `compilar.sh`: crea el APK con las herramientas oficiales de Android.
- `revisar.sh`: revisa el APK terminado.
- `probar.py`: abre la app en un teléfono virtual y comprueba que cada pestaña traiga noticias.
- `.github/workflows/apk.yml`: hace todo lo anterior en GitHub.

## Instalar

Descarga `lector-de-leo.apk` desde [Releases](https://github.com/loaizaleo/leo/releases) y ábrelo en el teléfono. Requiere Android 11 o posterior.

Las versiones publicadas se firman con la clave guardada en el secreto `FIRMA` del repositorio. Si ese secreto falta, la firma es temporal y hay que desinstalar la versión anterior antes de instalar la nueva.
