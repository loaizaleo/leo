package io.github.loaizaleo.lector;

import android.content.Context;
import android.util.AtomicFile;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Guarda las noticias y las traducciones en la carpeta privada de la app, para leer sin
 * internet. Nada de esto sale del teléfono; al desinstalar la app se borra.
 */
final class Almacen {
    private static final int TRADUCCIONES_MAXIMAS = 5000;
    private static Almacen unico;

    private final File noticias;
    private final File archivoTraducciones;
    /** Texto original y su versión en español. Al llenarse olvida las menos usadas. */
    private final Map<String, String> traducciones = Collections.synchronizedMap(
            new LinkedHashMap<String, String>(256, 0.75f, true) {
                private static final long serialVersionUID = 1;

                @Override
                protected boolean removeEldestEntry(Map.Entry<String, String> masVieja) {
                    return size() > TRADUCCIONES_MAXIMAS;
                }
            });

    static synchronized Almacen de(Context contexto) {
        if (unico == null) {
            unico = new Almacen(contexto.getApplicationContext().getFilesDir());
        }
        return unico;
    }

    private Almacen(File carpeta) {
        noticias = new File(carpeta, "noticias");
        archivoTraducciones = new File(carpeta, "traducciones.json");
        try {
            JSONObject json = new JSONObject(leer(archivoTraducciones));
            json.keys().forEachRemaining(k -> traducciones.put(k, json.optString(k)));
        } catch (IOException | JSONException e) {
            // Todavía no hay traducciones guardadas.
        }
    }

    /** Null si ese texto no se ha traducido. */
    String traduccion(String original) {
        return traducciones.get(original);
    }

    void traducido(String original, String enEspanol) {
        traducciones.put(original, enEspanol);
    }

    void guardarTraducciones() throws IOException {
        String json;
        synchronized (traducciones) {
            json = new JSONObject(traducciones).toString();
        }
        escribir(archivoTraducciones, json);
    }

    void guardar(Fuente fuente, List<Noticia> lista) throws IOException {
        JSONArray json = new JSONArray();
        try {
            for (Noticia n : lista) {
                json.put(new JSONObject()
                        .put("titulo", n.titulo)
                        .put("enlace", n.enlace)
                        .put("fecha", n.fecha == null ? null : n.fecha.toString())
                        .put("texto", n.texto));
            }
        } catch (JSONException e) {
            throw new IOException(e);
        }
        noticias.mkdirs();
        escribir(archivo(fuente), json.toString());
    }

    /** Una lista vacía si no hay nada guardado de esa fuente. */
    List<Noticia> guardadas(Fuente fuente) {
        List<Noticia> lista = new ArrayList<>();
        try {
            JSONArray json = new JSONArray(leer(archivo(fuente)));
            for (int i = 0; i < json.length(); i++) {
                JSONObject n = json.getJSONObject(i);
                lista.add(new Noticia(fuente, n.getString("titulo"), n.getString("enlace"),
                        n.has("fecha") ? Instant.parse(n.getString("fecha")) : null,
                        n.getString("texto")));
            }
        } catch (IOException | JSONException e) {
            return List.of();
        }
        return lista;
    }

    void borrar(Fuente fuente) {
        new AtomicFile(archivo(fuente)).delete();
    }

    /** Cuándo se guardó, en milisegundos; 0 si no hay nada de esa fuente. */
    long guardadaEn(Fuente fuente) {
        return archivo(fuente).lastModified();
    }

    private File archivo(Fuente fuente) {
        return new File(noticias, fuente.id + ".json");
    }

    static String leer(File archivo) throws IOException {
        return new String(new AtomicFile(archivo).readFully(), StandardCharsets.UTF_8);
    }

    /** Si algo falla a mitad de camino, queda la versión anterior. */
    static synchronized void escribir(File archivo, String texto) throws IOException {
        AtomicFile atomico = new AtomicFile(archivo);
        FileOutputStream salida = atomico.startWrite();
        try {
            salida.write(texto.getBytes(StandardCharsets.UTF_8));
            atomico.finishWrite(salida);
        } catch (IOException e) {
            atomico.failWrite(salida);
            throw e;
        }
    }
}
