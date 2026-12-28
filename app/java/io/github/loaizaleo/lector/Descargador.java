package io.github.loaizaleo.lector;

import android.text.Html;
import android.util.Xml;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;

import java.io.File;
import java.io.FileOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigInteger;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.function.LongConsumer;
import java.util.zip.GZIPInputStream;

/** Descarga las noticias y los modelos de idiomas. Es la única clase que usa internet. */
final class Descargador {
    /**
     * Algunos sitios envían miles de noticias (TechNode, 12 MB). La descarga se corta
     * al llegar a esta cantidad para no gastar datos móviles.
     */
    private static final int NOTICIAS_MAXIMAS = 30;
    /** Letras que se guardan de cada artículo. */
    private static final int TEXTO_MAXIMO = 30_000;
    private static final int ESPERA_MS = 20_000;
    private static final int REDIRECCIONES_MAXIMAS = 3;
    /** Identificación genérica: sin ella Android enviaría el modelo del teléfono. */
    private static final String AGENTE = "Mozilla/5.0 (compatible; LectorRSS/0.5)";

    private static final String ACEPTA_RSS =
            "application/rss+xml, application/atom+xml, application/xml, text/xml";

    private Descargador() {}

    /** Una página o un RSS que todavía no es una fuente, leído hasta cierto tamaño. */
    static final class Pagina {
        /** Donde terminó después de las redirecciones. */
        final String direccion;
        final byte[] contenido;

        Pagina(String direccion, byte[] contenido) {
            this.direccion = direccion;
            this.contenido = contenido;
        }
    }

    /**
     * Abre una dirección que escribió la persona. A diferencia de las descargas normales,
     * acepta que lleve a otro sitio, como de "ejemplo.com" a "www.ejemplo.com".
     */
    static Pagina explorar(String direccion, int maximo) throws IOException {
        HttpURLConnection conexion = abrir(direccion, ACEPTA_RSS + ", text/html", false);
        try {
            return new Pagina(conexion.getURL().toString(),
                    conexion.getInputStream().readNBytes(maximo));
        } finally {
            conexion.disconnect();
        }
    }

    static List<Noticia> descargar(Fuente fuente) throws IOException, XmlPullParserException {
        HttpURLConnection conexion = abrir(fuente.rss, ACEPTA_RSS, true);
        try {
            // Sin try-with-resources: cerrar la entrada descargaría el resto.
            return leer(fuente, conexion.getInputStream());
        } finally {
            conexion.disconnect();
        }
    }

    /**
     * Descarga y descomprime un archivo de un modelo. Solo le da su nombre final si su
     * huella SHA-256 es la esperada; si no, lo borra.
     */
    static void descargar(String direccion, String huella, File destino, LongConsumer avance)
            throws IOException {
        File temporal = new File(destino.getPath() + ".tmp");
        HttpURLConnection conexion = abrir(direccion, "*/*", true);
        try {
            MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
            try (InputStream entrada = new GZIPInputStream(
                            contar(conexion.getInputStream(), avance));
                    OutputStream salida = new FileOutputStream(temporal)) {
                byte[] bloque = new byte[64 * 1024];
                int leidos;
                while ((leidos = entrada.read(bloque)) != -1) {
                    sha256.update(bloque, 0, leidos);
                    salida.write(bloque, 0, leidos);
                }
            }
            String obtenida = String.format("%064x", new BigInteger(1, sha256.digest()));
            if (!obtenida.equals(huella) || !temporal.renameTo(destino)) {
                throw new IOException("el archivo de idioma llegó dañado");
            }
        } catch (NoSuchAlgorithmException e) {
            throw new IOException(e);
        } finally {
            conexion.disconnect();
            temporal.delete();
        }
    }

    /** Avisa cuántos bytes van llegando por internet, antes de descomprimir. */
    private static InputStream contar(InputStream entrada, LongConsumer avance) {
        return new FilterInputStream(entrada) {
            @Override
            public int read(byte[] bloque, int inicio, int largo) throws IOException {
                int leidos = super.read(bloque, inicio, largo);
                if (leidos > 0) {
                    avance.accept(leidos);
                }
                return leidos;
            }
        };
    }

    private static HttpURLConnection abrir(String texto, String acepta, boolean mismoSitio)
            throws IOException {
        URL direccion = new URL(texto);
        String sitio = direccion.getHost();
        for (int i = 0; i <= REDIRECCIONES_MAXIMAS; i++) {
            // Las redirecciones se revisan a mano para no salir nunca del sitio elegido.
            if (!direccion.getProtocol().equals("https")) {
                throw new IOException("el sitio no usa una conexión segura (HTTPS)");
            }
            if (mismoSitio && !direccion.getHost().equals(sitio)) {
                throw new IOException("redirige a otro sitio: " + direccion.getHost());
            }
            HttpURLConnection conexion = (HttpURLConnection) direccion.openConnection();
            conexion.setInstanceFollowRedirects(false);
            conexion.setConnectTimeout(ESPERA_MS);
            conexion.setReadTimeout(ESPERA_MS);
            conexion.setRequestProperty("User-Agent", AGENTE);
            conexion.setRequestProperty("Accept", acepta);
            int codigo;
            try {
                codigo = conexion.getResponseCode();
            } catch (IOException e) {
                conexion.disconnect();
                throw e;
            }
            if (codigo == HttpURLConnection.HTTP_OK) {
                return conexion;
            }
            String destino = conexion.getHeaderField("Location");
            conexion.disconnect();
            if (codigo < 300 || codigo >= 400 || destino == null) {
                throw new IOException("el sitio respondió con el código " + codigo);
            }
            direccion = new URL(direccion, destino);
        }
        throw new IOException("demasiadas redirecciones");
    }

    /** Lee RSS ("item", "pubDate") y Atom ("entry", "published" o "updated"). */
    private static List<Noticia> leer(Fuente fuente, InputStream entrada)
            throws IOException, XmlPullParserException {
        XmlPullParser xml = Xml.newPullParser();
        xml.setInput(entrada, null);
        List<Noticia> noticias = new ArrayList<>();
        String titulo = null;
        String enlace = null;
        Instant fecha = null;
        String texto = "";
        int nivelNoticia = -1;
        for (int e = xml.getEventType();
                e != XmlPullParser.END_DOCUMENT && noticias.size() < NOTICIAS_MAXIMAS;
                e = xml.next()) {
            if (e == XmlPullParser.START_TAG) {
                String etiqueta = xml.getName();
                if (nivelNoticia < 0 && (etiqueta.equals("item") || etiqueta.equals("entry"))) {
                    nivelNoticia = xml.getDepth();
                    titulo = null;
                    enlace = null;
                    fecha = null;
                    texto = "";
                } else if (nivelNoticia > 0 && xml.getDepth() == nivelNoticia + 1) {
                    if (xml.getPrefix() != null) {
                        // "content:encoded" trae el artículo; las demás no hacen falta.
                        if (etiqueta.equals("encoded")) {
                            texto = masLargo(texto, sinFormato(leerTexto(xml)));
                        }
                        continue;
                    }
                    switch (etiqueta) {
                        case "title":
                            titulo = Html.fromHtml(leerTexto(xml), Html.FROM_HTML_MODE_COMPACT)
                                    .toString().trim();
                            break;
                        case "link":
                            String href = xml.getAttributeValue(null, "href");
                            String tipo = xml.getAttributeValue(null, "rel");
                            if (href == null) {
                                enlace = leerTexto(xml).trim();
                            } else if (tipo == null || tipo.equals("alternate")) {
                                enlace = href.trim();
                            }
                            break;
                        case "description":
                        case "summary":
                        case "content":
                            texto = masLargo(texto, sinFormato(leerTexto(xml)));
                            break;
                        case "pubDate":
                        case "published":
                            fecha = leerFecha(leerTexto(xml).trim());
                            break;
                        case "updated":
                            Instant actualizada = leerFecha(leerTexto(xml).trim());
                            if (fecha == null) {
                                fecha = actualizada;
                            }
                            break;
                        default:
                            break;
                    }
                }
            } else if (e == XmlPullParser.END_TAG && xml.getDepth() == nivelNoticia) {
                nivelNoticia = -1;
                enlace = limpiarEnlace(enlace);
                if (titulo != null && !titulo.isEmpty() && enlace != null) {
                    noticias.add(new Noticia(fuente, titulo, enlace, fecha, texto));
                }
            }
        }
        return noticias;
    }

    private static String masLargo(String a, String b) {
        return b.length() > a.length() ? b : a;
    }

    /** Pasa de HTML a texto simple, con un párrafo por línea y sin imágenes. */
    private static String sinFormato(String html) {
        String limpio = html.replaceAll("(?is)<(script|style)\\b.*?</\\1>", "");
        String texto = Html.fromHtml(limpio, Html.FROM_HTML_MODE_COMPACT).toString()
                .replace("\uFFFC", "")
                .replaceAll("[ \\t\\u00A0]+", " ")
                .replaceAll("\\s*\\n\\s*", "\n")
                .trim();
        return texto.length() > TEXTO_MAXIMO ? texto.substring(0, TEXTO_MAXIMO) + "…" : texto;
    }

    /** Junta el texto de la etiqueta actual, aunque traiga otras etiquetas adentro. */
    static String leerTexto(XmlPullParser xml) throws IOException, XmlPullParserException {
        int nivel = xml.getDepth();
        StringBuilder texto = new StringBuilder();
        while (xml.next() != XmlPullParser.END_TAG || xml.getDepth() > nivel) {
            if (xml.getEventType() == XmlPullParser.TEXT) {
                texto.append(xml.getText());
            } else if (xml.getEventType() == XmlPullParser.END_DOCUMENT) {
                break;
            }
        }
        return texto.toString();
    }

    /** Quita las marcas de seguimiento "utm_" y descarta lo que no se pueda abrir con HTTPS. */
    private static String limpiarEnlace(String enlace) {
        if (enlace == null) {
            return null;
        }
        if (enlace.startsWith("http://")) {
            enlace = "https://" + enlace.substring("http://".length());
        }
        if (!enlace.startsWith("https://")) {
            return null;
        }
        return enlace.replaceAll("(?<=[?&])utm_[^&#]*&?", "").replaceAll("[?&](?=#|$)", "");
    }

    private static Instant leerFecha(String texto) {
        try {
            return ZonedDateTime.parse(texto, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant();
        } catch (DateTimeException e) {
            try {
                return OffsetDateTime.parse(texto).toInstant();
            } catch (DateTimeException e2) {
                return null;
            }
        }
    }
}
