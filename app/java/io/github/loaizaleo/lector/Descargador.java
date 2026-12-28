package io.github.loaizaleo.lector;

import android.text.Html;
import android.util.Xml;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/** Descarga y lee el RSS de una fuente. Es la única clase que usa internet. */
final class Descargador {
    private static final int ESPERA_MS = 20_000;
    private static final int TAMANO_MAXIMO = 8 * 1024 * 1024;
    private static final int REDIRECCIONES_MAXIMAS = 3;
    /** Identificación genérica: sin ella Android enviaría el modelo del teléfono. */
    private static final String AGENTE = "Mozilla/5.0 (compatible; LectorRSS/0.1)";

    private Descargador() {}

    static List<Noticia> descargar(Fuente fuente) throws IOException, XmlPullParserException {
        return leer(fuente, bajar(new URL(fuente.direccion)));
    }

    private static byte[] bajar(URL direccion) throws IOException {
        String sitio = direccion.getHost();
        for (int i = 0; i <= REDIRECCIONES_MAXIMAS; i++) {
            // Las redirecciones se revisan a mano para no salir nunca del sitio elegido.
            if (!direccion.getProtocol().equals("https") || !direccion.getHost().equals(sitio)) {
                throw new IOException("redirige a otro sitio: " + direccion.getHost());
            }
            HttpURLConnection conexion = (HttpURLConnection) direccion.openConnection();
            try {
                conexion.setInstanceFollowRedirects(false);
                conexion.setConnectTimeout(ESPERA_MS);
                conexion.setReadTimeout(ESPERA_MS);
                conexion.setRequestProperty("User-Agent", AGENTE);
                conexion.setRequestProperty("Accept", "application/rss+xml, application/xml, text/xml");
                int codigo = conexion.getResponseCode();
                String destino = conexion.getHeaderField("Location");
                if (codigo >= 300 && codigo < 400 && destino != null) {
                    direccion = new URL(direccion, destino);
                    continue;
                }
                if (codigo != HttpURLConnection.HTTP_OK) {
                    throw new IOException("el sitio respondió con el código " + codigo);
                }
                try (InputStream entrada = conexion.getInputStream()) {
                    return leerTodo(entrada);
                }
            } finally {
                conexion.disconnect();
            }
        }
        throw new IOException("demasiadas redirecciones");
    }

    private static byte[] leerTodo(InputStream entrada) throws IOException {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        byte[] bloque = new byte[16 * 1024];
        int leidos;
        while ((leidos = entrada.read(bloque)) != -1) {
            salida.write(bloque, 0, leidos);
            if (salida.size() > TAMANO_MAXIMO) {
                throw new IOException("respuesta demasiado grande");
            }
        }
        return salida.toByteArray();
    }

    private static List<Noticia> leer(Fuente fuente, byte[] rss)
            throws IOException, XmlPullParserException {
        XmlPullParser xml = Xml.newPullParser();
        xml.setInput(new ByteArrayInputStream(rss), null);
        List<Noticia> noticias = new ArrayList<>();
        String titulo = null;
        String enlace = null;
        Instant fecha = null;
        int nivelNoticia = -1;
        for (int e = xml.getEventType(); e != XmlPullParser.END_DOCUMENT; e = xml.next()) {
            if (e == XmlPullParser.START_TAG) {
                if (xml.getName().equals("item")) {
                    nivelNoticia = xml.getDepth();
                    titulo = null;
                    enlace = null;
                    fecha = null;
                } else if (nivelNoticia > 0 && xml.getDepth() == nivelNoticia + 1
                        && xml.getPrefix() == null) {
                    switch (xml.getName()) {
                        case "title":
                            titulo = Html.fromHtml(xml.nextText(), Html.FROM_HTML_MODE_COMPACT)
                                    .toString().trim();
                            break;
                        case "link":
                            enlace = xml.nextText().trim();
                            break;
                        case "pubDate":
                            fecha = leerFecha(xml.nextText().trim());
                            break;
                        default:
                            break;
                    }
                }
            } else if (e == XmlPullParser.END_TAG && xml.getDepth() == nivelNoticia) {
                nivelNoticia = -1;
                if (enlace != null && enlace.startsWith("http://")) {
                    enlace = "https://" + enlace.substring("http://".length());
                }
                if (titulo != null && !titulo.isEmpty()
                        && enlace != null && enlace.startsWith("https://")) {
                    noticias.add(new Noticia(fuente, titulo, enlace, fecha));
                }
            }
        }
        return noticias;
    }

    private static Instant leerFecha(String texto) {
        try {
            return ZonedDateTime.parse(texto, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant();
        } catch (DateTimeException e) {
            return null;
        }
    }
}
