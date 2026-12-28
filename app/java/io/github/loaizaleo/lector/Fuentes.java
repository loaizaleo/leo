package io.github.loaizaleo.lector;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * La lista de fuentes de esta persona: las que trae la app, menos las que ocultó, más las
 * que agregó. Se guarda solo en el teléfono. Se usa desde el hilo principal.
 */
final class Fuentes {
    static final int LARGO_NOMBRE = 80;
    static final int LARGO_TEMA = 30;
    private static Fuentes unica;

    private final File archivo;
    private final Almacen almacen;
    private final List<Fuente> propias = new ArrayList<>();
    private final Set<String> ocultas = new HashSet<>();
    private int cambios;
    private String temaPorAbrir;

    static Fuentes de(Context contexto) {
        if (unica == null) {
            unica = new Fuentes(contexto);
        }
        return unica;
    }

    private Fuentes(Context contexto) {
        archivo = new File(contexto.getFilesDir(), "fuentes.json");
        almacen = Almacen.de(contexto);
        try {
            sumar(Almacen.leer(archivo));
        } catch (IOException | JSONException e) {
            // Todavía no se ha cambiado la lista.
        }
    }

    /** Aumenta cada vez que la lista cambia. */
    int cambios() {
        return cambios;
    }

    List<Fuente> propias() {
        return List.copyOf(propias);
    }

    List<Fuente> visibles() {
        List<Fuente> lista = new ArrayList<>(Fuente.INCLUIDAS);
        lista.addAll(propias);
        lista.removeIf(f -> ocultas.contains(f.id));
        return lista;
    }

    boolean visible(Fuente fuente) {
        return !ocultas.contains(fuente.id);
    }

    /** Las pestañas que tienen alguna fuente; nunca está vacía. */
    List<String> temas() {
        Set<String> conFuentes = new LinkedHashSet<>();
        for (Fuente f : visibles()) {
            conFuentes.add(f.tema);
        }
        List<String> lista = todosLosTemas();
        lista.retainAll(conFuentes);
        return lista.isEmpty() ? List.of(Tema.INCLUIDOS.get(0)) : lista;
    }

    List<String> todosLosTemas() {
        Set<String> todos = new LinkedHashSet<>(Tema.INCLUIDOS);
        for (Fuente f : propias) {
            todos.add(f.tema);
        }
        return new ArrayList<>(todos);
    }

    /** Null si nadie sigue todavía ese RSS. */
    Fuente conRss(String rss) {
        for (List<Fuente> lista : List.of(Fuente.INCLUIDAS, propias)) {
            for (Fuente f : lista) {
                if (rss.equals(f.rss)) {
                    return f;
                }
            }
        }
        return null;
    }

    void agregar(Fuente fuente) throws IOException {
        propias.add(fuente);
        temaPorAbrir = fuente.tema;
        guardar();
    }

    void quitar(Fuente fuente) throws IOException {
        propias.remove(fuente);
        ocultas.remove(fuente.id);
        almacen.borrar(fuente);
        guardar();
    }

    void mostrar(Fuente fuente, boolean visible) throws IOException {
        if (visible) {
            ocultas.remove(fuente.id);
        } else {
            ocultas.add(fuente.id);
        }
        guardar();
    }

    /** La pestaña de la última fuente agregada, una sola vez; después, null. */
    String tomarTemaPorAbrir() {
        String tema = temaPorAbrir;
        temaPorAbrir = null;
        return tema;
    }

    /** La lista como texto, para guardarla en un archivo. */
    String copia() throws IOException {
        try {
            JSONArray lista = new JSONArray();
            for (Fuente f : propias) {
                lista.put(new JSONObject()
                        .put("nombre", f.nombre)
                        .put("tema", f.tema)
                        .put("idioma", f.idioma.name())
                        .put("sitio", f.sitio)
                        .put("rss", f.rss));
            }
            return new JSONObject()
                    .put("propias", lista)
                    .put("ocultas", new JSONArray(ocultas))
                    .toString(2);
        } catch (JSONException e) {
            throw new IOException(e);
        }
    }

    /** Suma a la lista actual lo que haya en una copia. Devuelve cuántas fuentes agregó. */
    int recuperar(String copia) throws IOException, JSONException {
        int agregadas = sumar(copia);
        guardar();
        return agregadas;
    }

    private int sumar(String copia) throws JSONException {
        JSONObject json = new JSONObject(copia);
        JSONArray lista = json.getJSONArray("propias");
        JSONArray idsOcultos = json.getJSONArray("ocultas");
        // Se lee todo antes de cambiar algo, por si el archivo está dañado.
        List<Fuente> leidas = new ArrayList<>();
        for (int i = 0; i < lista.length(); i++) {
            JSONObject f = lista.getJSONObject(i);
            String nombre = f.getString("nombre").trim();
            String tema = f.getString("tema").trim();
            String sitio = f.getString("sitio");
            String rss = f.getString("rss");
            if (nombre.isEmpty() || nombre.length() > LARGO_NOMBRE
                    || tema.isEmpty() || tema.length() > LARGO_TEMA
                    || !sitio.startsWith("https://") || !rss.startsWith("https://")) {
                throw new JSONException("fuente no válida");
            }
            Idioma idioma;
            try {
                idioma = Idioma.valueOf(f.getString("idioma"));
            } catch (IllegalArgumentException e) {
                idioma = Idioma.OTRO;
            }
            leidas.add(Fuente.propia(tema, nombre, idioma, sitio, rss));
        }
        int agregadas = 0;
        for (Fuente f : leidas) {
            if (conRss(f.rss) == null) {
                propias.add(f);
                agregadas++;
            }
        }
        for (int i = 0; i < idsOcultos.length(); i++) {
            ocultas.add(idsOcultos.getString(i));
        }
        return agregadas;
    }

    private void guardar() throws IOException {
        cambios++;
        Almacen.escribir(archivo, copia());
    }
}
