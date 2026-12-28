# Lector de Leo

App Android pequeña para leer noticias por RSS, con una pestaña por tema: Investigación, Literatura, IA y educación, India, Colombia, Rusia, China y Asia, Europa y mundo, y Español.

La lista completa de sitios está en [`Fuente.java`](app/java/io/github/loaizaleo/lector/Fuente.java). Los que no ofrecen RSS aparecen al final de su pestaña como enlace. Al tocar una noticia se lee el texto que el sitio envía por RSS, con un botón para abrir el original en el navegador.

## Tus propias fuentes

En **Fuentes → Agregar fuente** se pega la dirección de un sitio o de su RSS. La app busca el RSS, muestra los últimos titulares y la dirección a la que se va a conectar, y deja elegir el nombre, el idioma y la pestaña, o crear una nueva. Solo funciona con sitios que ofrezcan RSS.

Ahí mismo se apagan las fuentes que no interesan y se quitan las agregadas. La lista se guarda solo en el teléfono. **Guardar copia** la escribe en un archivo que tú eliges, para recuperarla si desinstalas la app.

## Traducción al español

La app traduce los titulares y el texto de las noticias dentro del teléfono con [Bergamot](https://github.com/browsermt/bergamot-translator), el motor de traducción abierto de un proyecto europeo en el que participó Mozilla, y los modelos que Mozilla publica para Firefox. El original aparece debajo, porque la traducción automática comete errores.

Los idiomas se descargan solo si los aceptas, una vez, y pesan entre 25 y 38 MB cada uno. Después, traducir no usa internet.

## Leer sin internet

Las noticias de cada pestaña que abres, sus textos y sus traducciones quedan guardados en el teléfono. Con **Actualizar → Guardar todas para leer sin internet** se descargan todas las pestañas de una vez.

## Qué hace y qué no hace

- Pide un solo permiso: internet.
- Solo descarga noticias de las direcciones RSS de esa lista, de las fuentes que tú agregues, y los idiomas que aceptes, desde el almacén de Mozilla en Google Cloud (`Modelo.java`), siempre con HTTPS. Una pestaña no descarga nada hasta que la abres.
- Lo único de terceros es el motor de traducción. No trae anuncios, cuentas ni estadísticas de uso, y quita de los enlaces las marcas de seguimiento `utm_`.
- No envía datos personales. Lo que guarda queda en la carpeta privada de la app y se borra al desinstalarla. Como cualquier página que visitas, cada sitio ve la dirección IP desde la que te conectas.
- El motor funciona en el WebView de Android, con la red bloqueada. El WebView es una pieza del sistema que Google actualiza por su cuenta; la app le pide no enviar estadísticas.
- Solo funciona mientras está abierta.

`revisar.sh` comprueba los permisos, el código incluido, que el motor sea idéntico al paquete oficial y las direcciones en cada APK. Si aparece algo no previsto, la compilación falla. Las fuentes que tú agregas no están en el APK, así que esa revisión no las cubre: la app te muestra cada dirección antes de agregarla.

## Archivos

- `app/`: el código y el diseño. `Descargador.java` es la única parte que usa internet y `Traductor.java` maneja el motor de traducción.
- `compilar.sh`: crea el APK con las herramientas oficiales de Android.
- `revisar.sh`: revisa el APK terminado.
- `probar.py`: abre la app en un teléfono virtual y comprueba que cada pestaña traiga noticias, que se traduzcan, que se puedan agregar fuentes y que se lea sin internet.
- `.github/workflows/apk.yml`: hace todo lo anterior en GitHub.

## Instalar

Descarga `lector-de-leo.apk` desde [Releases](https://github.com/loaizaleo/leo/releases) y ábrelo en el teléfono. Requiere Android 11 o posterior.

Las versiones publicadas se firman con la clave guardada en el secreto `FIRMA` del repositorio. Si ese secreto falta, la firma es temporal y hay que desinstalar la versión anterior antes de instalar la nueva.
