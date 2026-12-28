package io.github.loaizaleo.lector;

import android.text.Html;
import android.util.Xml;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Encuentra el RSS de un sitio a partir de la dirección que escribió la persona. */
final class Buscador {
    private static final int PAGINA_MAXIMA = 1_000_000;
    private static final int INTENTOS_MAXIMOS = 4;
    /** Donde suele estar el RSS cuando la página no lo anuncia. */
    private static final List<String> RUTAS_COMUNES =
            List.of("/feed/", "/rss.xml", "/feed.xml", "/rss");
    private static final Pattern DIRECCION = Pattern.compile("https?://\\S+");
    private static final Pattern ENLACE = Pattern.compile("(?is)<link\\b[^>]*>");
    private static final Pattern ATRIBUTO =
            Pattern.compile("(?is)\\b(type|href|title)\\s*=\\s*(\"[^\"]*\"|'[^']*'|[^\\s>]+)");
    private static final Pattern IDIOMA_PAGINA =
            Pattern.compile("(?is)<html\\b[^>]*\\blang\\s*=\\s*[\"']?([a-z]{2})");

    private Buscador() {}

    /** Un RSS que ya se pudo leer. */
    static final class Hallazgo {
        final String sitio;
        final String rss;
        final String nombre;
        final Idioma idioma;
        final List<Noticia> noticias;

        Hallazgo(String sitio, String rss, String nombre, Idioma idioma, List<Noticia> noticias) {
            this.sitio = sitio;
            this.rss = rss;
            this.nombre = nombre;
            this.idioma = idioma;
            this.noticias = noticias;
        }
    }

    /** Null si el sitio respondió pero no tiene un RSS que se pueda leer. */
    static Hallazgo buscar(String escrito) throws IOException {
        Descargador.Pagina pagina = Descargador.explorar(arreglar(escrito), PAGINA_MAXIMA);
        if (esRss(pagina)) {
            return probar(pagina, null, "");
        }
        String html = new String(pagina.contenido, StandardCharsets.UTF_8);
        Matcher idioma = IDIOMA_PAGINA.matcher(html);
        String codigo = idioma.find() ? idioma.group(1).toLowerCase(Locale.ROOT) : "";
        Set<String> candidatas = anunciadas(html, pagina.direccion);
        if (candidatas.isEmpty()) {
            for (String ruta : RUTAS_COMUNES) {
                candidatas.add(new URL(new URL(pagina.direccion), ruta).toString());
            }
        }
        int intentos = 0;
        for (String candidata : candidatas) {
            if (intentos++ == INTENTOS_MAXIMOS) {
                break;
            }
            try {
                Descargador.Pagina posible = Descargador.explorar(candidata, PAGINA_MAXIMA);
                Hallazgo hallazgo =
                        esRss(posible) ? probar(posible, pagina.direccion, codigo) : null;
                if (hallazgo != null) {
                    return hallazgo;
                }
            } catch (IOException e) {
                // Se prueba con la siguiente.
            }
        }
        return null;
    }

    /** Acepta "ejemplo.com", una dirección completa o un texto compartido que la contenga. */
    private static String arreglar(String escrito) throws IOException {
        String texto = escrito.trim();
        Matcher direccion = DIRECCION.matcher(texto);
        if (direccion.find()) {
            texto = direccion.group();
        }
        texto = "https://" + texto.replaceFirst("(?i)^(https?|feed)://", "");
        try {
            String servidor = new URL(texto).getHost();
            if (servidor.contains(".") && !texto.matches(".*\\s.*")) {
                return texto;
            }
        } catch (MalformedURLException e) {
            // Se avisa abajo.
        }
        throw new IOException("esa dirección no es válida");
    }

    private static boolean esRss(Descargador.Pagina pagina) {
        String inicio = new String(pagina.contenido, 0, Math.min(pagina.contenido.length, 3000),
                StandardCharsets.UTF_8);
        return Pattern.compile("<(rss|feed|rdf:RDF)\\b").matcher(inicio).find()
                && !inicio.toLowerCase(Locale.ROOT).contains("<html");
    }

    /** Los RSS que la página anuncia en su encabezado, sin los de comentarios. */
    private static Set<String> anunciadas(String html, String base) throws IOException {
        Set<String> lista = new LinkedHashSet<>();
        Matcher enlace = ENLACE.matcher(html);
        while (enlace.find()) {
            String tipo = "";
            String destino = "";
            String titulo = "";
            Matcher atributo = ATRIBUTO.matcher(enlace.group());
            while (atributo.find()) {
                String valor = atributo.group(2).replaceAll("^[\"']|[\"']$", "")
                        .replace("&amp;", "&").trim();
                switch (atributo.group(1).toLowerCase(Locale.ROOT)) {
                    case "type":
                        tipo = valor.toLowerCase(Locale.ROOT);
                        break;
                    case "href":
                        destino = valor;
                        break;
                    default:
                        titulo = valor.toLowerCase(Locale.ROOT);
                        break;
                }
            }
            if (!tipo.matches("application/(rss|atom)\\+xml.*") || destino.isEmpty()
                    || destino.contains("/comments/") || titulo.contains("comment")
                    || titulo.contains("comentario")) {
                continue;
            }
            try {
                String completa = new URL(new URL(base), destino).toString();
                lista.add(completa.replaceFirst("^http://", "https://"));
            } catch (MalformedURLException e) {
                // Se ignora ese enlace.
            }
        }
        return lista;
    }

    /** Lo descarga igual que después lo hará la app. Null si no trae noticias. */
    private static Hallazgo probar(Descargador.Pagina rss, String sitio, String codigo)
            throws IOException {
        String servidor = new URL(rss.direccion).getHost();
        String nombre = "";
        String enlace = "";
        try {
            XmlPullParser xml = Xml.newPullParser();
            xml.setInput(new ByteArrayInputStream(rss.contenido), null);
            for (int e = xml.getEventType(); e != XmlPullParser.END_DOCUMENT; e = xml.next()) {
                if (e != XmlPullParser.START_TAG) {
                    continue;
                }
                String etiqueta = xml.getName();
                if (etiqueta.equals("item") || etiqueta.equals("entry")) {
                    break;
                }
                if (etiqueta.equals("feed")) {
                    String propio = xml.getAttributeValue(null, "lang");
                    codigo = propio == null ? codigo : propio;
                } else if (etiqueta.equals("image") || etiqueta.equals("author")) {
                    // Tienen su propio título o enlace, que no son los del sitio.
                    Descargador.leerTexto(xml);
                } else if (etiqueta.equals("title") && nombre.isEmpty()) {
                    nombre = Html.fromHtml(Descargador.leerTexto(xml),
                            Html.FROM_HTML_MODE_COMPACT).toString().trim();
                } else if (etiqueta.equals("language")) {
                    codigo = Descargador.leerTexto(xml).trim();
                } else if (etiqueta.equals("link") && xml.getPrefix() == null
                        && enlace.isEmpty()) {
                    String destino = xml.getAttributeValue(null, "href");
                    String relacion = xml.getAttributeValue(null, "rel");
                    if (destino == null) {
                        enlace = Descargador.leerTexto(xml).trim();
                    } else if (relacion == null || relacion.equals("alternate")) {
                        enlace = destino;
                    }
                }
            }
        } catch (XmlPullParserException e) {
            // Si está cortado o mal escrito, la descarga de abajo lo dirá.
        }
        if (nombre.isEmpty()) {
            nombre = servidor;
        } else if (nombre.length() > Fuentes.LARGO_NOMBRE) {
            nombre = nombre.substring(0, Fuentes.LARGO_NOMBRE);
        }
        if (sitio == null) {
            enlace = enlace.replaceFirst("^http://", "https://");
            sitio = enlace.startsWith("https://") ? enlace : "https://" + servidor + "/";
        }
        List<Noticia> noticias;
        try {
            noticias = Descargador.descargar(
                    Fuente.propia("", nombre, Idioma.OTRO, sitio, rss.direccion));
        } catch (XmlPullParserException e) {
            return null;
        }
        return noticias.isEmpty() ? null
                : new Hallazgo(sitio, rss.direccion, nombre, reconocer(codigo, noticias), noticias);
    }

    /** Por las letras de los titulares o, si no basta, por lo que declara el sitio. */
    private static Idioma reconocer(String codigo, List<Noticia> noticias) {
        List<String> titulos = new ArrayList<>();
        for (Noticia n : noticias) {
            titulos.add(n.titulo);
        }
        String texto = String.join(" ", titulos);
        String inicio = codigo.toLowerCase(Locale.ROOT);
        if (texto.matches("(?s).*[\\u3040-\\u30FF\\uAC00-\\uD7AF].*")) {
            return Idioma.OTRO;
        }
        if (texto.matches("(?s).*\\p{IsHan}{4}.*")) {
            return Idioma.CHINO;
        }
        for (Idioma i : Idioma.values()) {
            if (!i.codigo.isEmpty() && inicio.startsWith(i.codigo)) {
                return i;
            }
        }
        if (inicio.isEmpty() && texto.matches("(?s).*[а-я]{4}.*")) {
            return Idioma.RUSO;
        }
        return Idioma.OTRO;
    }
}
