package io.github.loaizaleo.lector;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Bundle;
import android.text.format.DateUtils;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import org.xmlpull.v1.XmlPullParserException;

import java.io.File;
import java.io.IOException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Única pantalla: una pestaña por tema y sus noticias, de la más nueva a la más vieja.
 * Cada tema se descarga al abrirlo por primera vez, para no gastar datos en los demás.
 */
public final class MainActivity extends Activity {
    private static final int DESCARGAS_A_LA_VEZ = 6;
    /** Pocos por vez, para que los primeros aparezcan pronto. */
    private static final int TITULARES_POR_TANDA = 6;

    private final ExecutorService hilos = Executors.newFixedThreadPool(DESCARGAS_A_LA_VEZ);
    private final Map<Fuente, List<Noticia>> descargadas = new EnumMap<>(Fuente.class);
    private final Map<Fuente, String> fallos = new EnumMap<>(Fuente.class);
    private final Set<Fuente> pendientes = EnumSet.noneOf(Fuente.class);
    private final Map<Tema, TextView> pestanas = new EnumMap<>(Tema.class);
    /** Lo que se ve en la lista: las noticias y, al final, los sitios que solo tienen enlace. */
    private final List<Noticia> visibles = new ArrayList<>();
    /** Titular original y su versión en español. */
    private final Map<String, String> traducciones = new HashMap<>();
    private Tema tema = Tema.values()[0];
    private File carpetaModelos;
    private Traductor traductor;
    private boolean descargandoIdiomas;
    private ArrayAdapter<Noticia> adaptador;
    private ListView lista;
    private TextView estado;
    private Button actualizar;
    private Button traducir;

    @Override
    protected void onCreate(Bundle guardado) {
        super.onCreate(guardado);
        setContentView(R.layout.principal);
        estado = findViewById(R.id.estado);
        actualizar = findViewById(R.id.actualizar);
        actualizar.setOnClickListener(v -> descargar(tema));
        traducir = findViewById(R.id.traducir);
        traducir.setOnClickListener(v -> ofrecerIdiomas());
        carpetaModelos = new File(getFilesDir(), "modelos");
        traductor = new Traductor(this, carpetaModelos);

        findViewById(R.id.raiz).setOnApplyWindowInsetsListener((vista, bordes) -> {
            Insets b = bordes.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            vista.setPadding(b.left, b.top, b.right, b.bottom);
            return WindowInsets.CONSUMED;
        });

        adaptador = new Adaptador();
        lista = findViewById(R.id.lista);
        lista.setAdapter(adaptador);
        lista.setOnItemClickListener((padre, vista, posicion, id) -> abrir(visibles.get(posicion)));

        LinearLayout barra = findViewById(R.id.pestanas);
        for (Tema t : Tema.values()) {
            TextView pestana = (TextView) getLayoutInflater().inflate(R.layout.pestana, barra, false);
            pestana.setText(t.nombre);
            pestana.setOnClickListener(v -> elegir(t));
            barra.addView(pestana);
            pestanas.put(t, pestana);
        }
        elegir(tema);
    }

    @Override
    protected void onDestroy() {
        hilos.shutdownNow();
        traductor.cerrar();
        super.onDestroy();
    }

    private void elegir(Tema nuevo) {
        tema = nuevo;
        pestanas.forEach((t, pestana) -> pestana.setSelected(t == nuevo));
        lista.setSelection(0);
        boolean abiertoAntes = false;
        for (Fuente f : Fuente.values()) {
            abiertoAntes |= f.tema == nuevo
                    && (descargadas.containsKey(f) || fallos.containsKey(f) || pendientes.contains(f));
        }
        if (abiertoAntes) {
            mostrar();
        } else {
            descargar(nuevo);
        }
    }

    private void descargar(Tema elegido) {
        for (Fuente fuente : Fuente.values()) {
            if (fuente.tema != elegido || fuente.rss == null || !pendientes.add(fuente)) {
                continue;
            }
            hilos.execute(() -> {
                List<Noticia> nuevas = null;
                String fallo = null;
                try {
                    nuevas = Descargador.descargar(fuente);
                } catch (IOException | XmlPullParserException e) {
                    fallo = explicar(e);
                }
                List<Noticia> recibidas = nuevas;
                String motivo = fallo;
                runOnUiThread(() -> recibir(fuente, recibidas, motivo));
            });
        }
        mostrar();
    }

    /** Si una fuente falla, se conservan sus noticias anteriores. */
    private void recibir(Fuente fuente, List<Noticia> nuevas, String fallo) {
        pendientes.remove(fuente);
        if (nuevas != null) {
            descargadas.put(fuente, nuevas);
            fallos.remove(fuente);
        } else {
            fallos.put(fuente, fallo);
        }
        if (fuente.tema == tema) {
            mostrar();
        }
    }

    private void mostrar() {
        List<Noticia> noticias = new ArrayList<>();
        List<Noticia> enlaces = new ArrayList<>();
        StringBuilder avisos = new StringBuilder();
        boolean descargando = false;
        for (Fuente f : Fuente.values()) {
            if (f.tema != tema) {
                continue;
            }
            descargando |= pendientes.contains(f);
            noticias.addAll(descargadas.getOrDefault(f, List.of()));
            if (fallos.containsKey(f)) {
                avisos.append('\n').append(f.nombre).append(": ").append(fallos.get(f));
            }
            if (f.rss == null || fallos.containsKey(f)) {
                enlaces.add(new Noticia(f, getString(R.string.abrir_sitio), f.sitio, null));
            }
        }
        noticias.sort(Comparator.comparing(
                (Noticia n) -> n.fecha == null ? Instant.EPOCH : n.fecha).reversed());
        String resumen = descargando
                ? getString(R.string.descargando)
                : getString(R.string.resumen, noticias.size());
        estado.setText(resumen + avisos);
        actualizar.setEnabled(!descargando);

        visibles.clear();
        visibles.addAll(noticias);
        visibles.addAll(enlaces);
        adaptador.notifyDataSetChanged();
        mostrarBotonTraducir();
        traducirSiguientes();
    }

    /** Los modelos que faltan para traducir la pestaña actual. */
    private Set<Modelo> modelosFaltantes() {
        Set<Modelo> faltan = EnumSet.noneOf(Modelo.class);
        for (Fuente f : Fuente.values()) {
            if (f.tema == tema && f.rss != null) {
                faltan.addAll(f.idioma.modelos);
            }
        }
        faltan.removeIf(m -> m.instalado(carpetaModelos));
        return faltan;
    }

    private static int megas(Set<Modelo> modelos) {
        return modelos.stream().mapToInt(m -> m.megas).sum();
    }

    private void mostrarBotonTraducir() {
        if (descargandoIdiomas) {
            return;
        }
        Set<Modelo> faltan = modelosFaltantes();
        traducir.setVisibility(faltan.isEmpty() ? View.GONE : View.VISIBLE);
        traducir.setEnabled(true);
        traducir.setText(getString(R.string.traducir, megas(faltan)));
    }

    private void ofrecerIdiomas() {
        Set<Modelo> faltan = modelosFaltantes();
        new AlertDialog.Builder(this)
                .setTitle(R.string.idiomas_titulo)
                .setMessage(getString(R.string.idiomas_mensaje, megas(faltan)))
                .setPositiveButton(R.string.descargar, (d, b) -> descargarIdiomas(faltan))
                .setNegativeButton(R.string.ahora_no, null)
                .show();
    }

    private void descargarIdiomas(Set<Modelo> faltan) {
        int total = megas(faltan);
        descargandoIdiomas = true;
        traducir.setEnabled(false);
        traducir.setText(getString(R.string.descargando_idiomas, 0, total));
        hilos.execute(() -> {
            String fallo = null;
            AtomicLong recibidos = new AtomicLong();
            try {
                carpetaModelos.mkdirs();
                for (Modelo m : faltan) {
                    for (int i = 0; i < Modelo.PARTES.length; i++) {
                        File archivo = m.archivo(carpetaModelos, i);
                        if (archivo.exists()) {
                            continue;
                        }
                        Descargador.descargar(m.direcciones[i], m.huellas[i], archivo, n -> {
                            long antes = recibidos.getAndAdd(n) / 1_000_000;
                            long ahora = recibidos.get() / 1_000_000;
                            if (ahora != antes) {
                                runOnUiThread(() -> traducir.setText(
                                        getString(R.string.descargando_idiomas, ahora, total)));
                            }
                        });
                    }
                }
            } catch (IOException e) {
                fallo = explicar(e);
            }
            String motivo = fallo;
            runOnUiThread(() -> {
                descargandoIdiomas = false;
                if (motivo != null) {
                    Toast.makeText(this, getString(R.string.idiomas_fallo, motivo),
                            Toast.LENGTH_LONG).show();
                }
                mostrarBotonTraducir();
                traducirSiguientes();
            });
        });
    }

    /** Traduce los primeros titulares pendientes de la pestaña y sigue hasta terminar. */
    private void traducirSiguientes() {
        if (traductor.ocupado() || isDestroyed()) {
            return;
        }
        Idioma idioma = null;
        List<String> tanda = new ArrayList<>();
        for (Noticia n : visibles) {
            Idioma suyo = n.fuente.idioma;
            if (n.fecha == null && n.enlace.equals(n.fuente.sitio)
                    || suyo.modelos.isEmpty()
                    || idioma != null && idioma != suyo
                    || traducciones.containsKey(n.titulo)
                    || !suyo.modelos.stream().allMatch(m -> m.instalado(carpetaModelos))) {
                continue;
            }
            idioma = suyo;
            tanda.add(n.titulo);
            if (tanda.size() == TITULARES_POR_TANDA) {
                break;
            }
        }
        if (idioma == null) {
            return;
        }
        traductor.traducir(idioma, tanda, traducidos -> {
            for (int i = 0; i < tanda.size(); i++) {
                traducciones.put(tanda.get(i), traducidos.get(i));
            }
            adaptador.notifyDataSetChanged();
            traducirSiguientes();
        }, motivo -> Toast.makeText(this, getString(R.string.traduccion_fallo, motivo),
                Toast.LENGTH_LONG).show());
    }

    private String explicar(Exception e) {
        if (e instanceof UnknownHostException) {
            return getString(R.string.sin_internet);
        }
        if (e instanceof SocketTimeoutException) {
            return getString(R.string.tardo);
        }
        if (e instanceof XmlPullParserException) {
            return getString(R.string.rss_invalido);
        }
        return e.getMessage();
    }

    private void abrir(Noticia noticia) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(noticia.enlace))
                    .addCategory(Intent.CATEGORY_BROWSABLE));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.sin_navegador, Toast.LENGTH_LONG).show();
        }
    }

    private final class Adaptador extends ArrayAdapter<Noticia> {
        Adaptador() {
            super(MainActivity.this, R.layout.noticia, visibles);
        }

        @Override
        public View getView(int posicion, View reciclada, ViewGroup padre) {
            View fila = reciclada != null
                    ? reciclada
                    : getLayoutInflater().inflate(R.layout.noticia, padre, false);
            Noticia noticia = visibles.get(posicion);
            String origen = noticia.fuente.nombre + " · " + noticia.fuente.idioma.nombre;
            if (noticia.fecha != null) {
                origen += " · " + DateUtils.getRelativeTimeSpanString(
                        noticia.fecha.toEpochMilli(),
                        System.currentTimeMillis(),
                        DateUtils.MINUTE_IN_MILLIS);
            }
            ((TextView) fila.findViewById(R.id.origen)).setText(origen);
            String traducido = traducciones.get(noticia.titulo);
            ((TextView) fila.findViewById(R.id.titulo))
                    .setText(traducido == null ? noticia.titulo : traducido);
            TextView original = fila.findViewById(R.id.original);
            original.setText(noticia.titulo);
            original.setVisibility(traducido == null ? View.GONE : View.VISIBLE);
            return fila;
        }
    }
}
