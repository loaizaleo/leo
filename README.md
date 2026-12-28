# Lector de Leo

App Android pequeña para leer noticias por RSS, con una pestaña por tema: Investigación, Literatura, IA y educación, India, Colombia, Rusia, China y Asia, Europa y mundo, y Español.

La lista completa de sitios está en [`Fuente.java`](app/java/io/github/loaizaleo/lector/Fuente.java). Los que no ofrecen RSS aparecen al final de su pestaña como enlace. Al tocar una noticia se lee el texto que el sitio envía por RSS, con un botón para abrir el original en el navegador.

## Titulares en español

La app traduce los titulares dentro del teléfono con [Bergamot](https://github.com/browsermt/bergamot-translator), el motor de traducción abierto de un proyecto europeo en el que participó Mozilla, y los modelos que Mozilla publica para Firefox. El original aparece debajo, porque la traducción automática comete errores.

Los idiomas se descargan solo si los aceptas, una vez, y pesan entre 25 y 38 MB cada uno. Después, traducir no usa internet.

## Leer sin internet

Las noticias de cada pestaña que abres, sus textos y sus traducciones quedan guardados en el teléfono. Con **Actualizar → Guardar todas para leer sin internet** se descargan todas las pestañas de una vez.

## Qué hace y qué no hace

- Pide un solo permiso: internet.
- Solo descarga noticias de las direcciones RSS de esa lista y los idiomas que aceptes, desde el almacén de Mozilla en Google Cloud (`Modelo.java`), siempre con HTTPS. Una pestaña no descarga nada hasta que la abres.
- Lo único de terceros es el motor de traducción. No trae anuncios, cuentas ni estadísticas de uso, y quita de los enlaces las marcas de seguimiento `utm_`.
- No envía datos personales. Lo que guarda queda en la carpeta privada de la app y se borra al desinstalarla. Como cualquier página que visitas, cada sitio ve la dirección IP desde la que te conectas.
- El motor funciona en el WebView de Android, con la red bloqueada. El WebView es una pieza del sistema que Google actualiza por su cuenta; la app le pide no enviar estadísticas.
- Solo funciona mientras está abierta.

`revisar.sh` comprueba los permisos, el código incluido, que el motor sea idéntico al paquete oficial y las direcciones en cada APK. Si aparece algo no previsto, la compilación falla.

## Archivos

- `app/`: el código y el diseño. `Descargador.java` es la única parte que usa internet y `Traductor.java` maneja el motor de traducción.
- `compilar.sh`: crea el APK con las herramientas oficiales de Android.
- `revisar.sh`: revisa el APK terminado.
- `probar.py`: abre la app en un teléfono virtual y comprueba que cada pestaña traiga noticias y que se traduzcan.
- `.github/workflows/apk.yml`: hace todo lo anterior en GitHub.

## Instalar

Descarga `lector-de-leo.apk` desde [Releases](https://github.com/loaizaleo/leo/releases) y ábrelo en el teléfono. Requiere Android 11 o posterior.

Las versiones publicadas se firman con la clave guardada en el secreto `FIRMA` del repositorio. Si ese secreto falta, la firma es temporal y hay que desinstalar la versión anterior antes de instalar la nueva.
