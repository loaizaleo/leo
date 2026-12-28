# Lector de Leo

App Android pequeña para leer noticias por RSS. Es una versión de prueba con tres fuentes:

| Fuente | Idioma | Dirección |
|---|---|---|
| N+1 | Ruso | `https://nplus1.ru/rss` |
| QbitAI | Chino | `https://www.qbitai.com/feed` |
| Xataka | Español | `https://www.xataka.com/feedburner.xml` |

Al tocar una noticia se abre el original en el navegador. La app todavía no traduce.

## Qué hace y qué no hace

- Pide un solo permiso: internet.
- Solo descarga noticias de las tres direcciones de la tabla, siempre con HTTPS.
- No trae librerías de terceros, anuncios, cuentas ni estadísticas de uso.
- No guarda ni envía datos personales. Como cualquier página que visitas, cada sitio ve la dirección IP desde la que te conectas.
- Solo funciona mientras está abierta.

`revisar.sh` comprueba los permisos, el código incluido y las direcciones en cada APK. Si aparece algo no previsto, la compilación falla.

## Archivos

- `app/`: el código y el diseño. `Descargador.java` es la única parte que usa internet.
- `compilar.sh`: crea el APK con las herramientas oficiales de Android.
- `revisar.sh`: revisa el APK terminado.
- `probar.sh`: abre la app en un teléfono virtual y comprueba las tres fuentes.
- `.github/workflows/apk.yml`: hace todo lo anterior en GitHub.

## Instalar

Descarga `lector-de-leo.apk` desde [Releases](https://github.com/loaizaleo/leo/releases) y ábrelo en el teléfono. Requiere Android 11 o posterior. En esta etapa hay que desinstalar la versión anterior antes de instalar una nueva.
