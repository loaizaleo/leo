package io.github.loaizaleo.lector;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Insets;
import android.graphics.Rect;
import android.os.Bundle;
import android.text.format.DateUtils;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import org.xmlpull.v1.XmlPullParserException;

import java.io.File;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Pantalla principal: una pestaña por tema y sus noticias, de la más nueva a la más vieja.
 * Al abrir un tema se ven las noticias guardadas y luego se descargan las nuevas, para no
 * gastar datos en los demás.
 */
public final class MainActivity extends Activity {
    private static final int DESCARGAS_A_LA_VEZ = 6;
    /** Pocos por vez, para que los primeros aparezcan pronto. */
    private static final int TITULARES_POR_TANDA = 6;

    private final ExecutorService hilos = Executors.newFixedThreadPool(DESCARGAS_A_LA_VEZ);
    private final Map<Fuente, List<Noticia>> descargadas = new HashMap<>();
    private final Map<Fuente, String> fallos = new HashMap<>();
    private final Set<Fuente> pendientes = new HashSet<>();
    private final Map<String, TextView> pestanas = new HashMap<>();
    /** Lo que se ve en la lista: las noticias y, al final, los sitios que solo tienen enlace. */
    private final List<Noticia> visibles = new ArrayList<>();
    private final Set<String> abiertos = new HashSet<>();
    private String tema;
    private Almacen almacen;
    private Fuentes fuentes;
    /** La versión de la lista de fuentes que se está mostrando. */
    private int cambiosVistos;
    private Traductor traductor;
    private boolean traduciendo;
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
        actualizar.setOnClickListener(v -> elegirQueActualizar());
        traducir = findViewById(R.id.traducir);
        traducir.setOnClickListener(v -> ofrecerIdiomas());
        almacen = Almacen.de(this);
        fuentes = Fuentes.de(this);
        traductor = Traductor.de(this);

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

        findViewById(R.id.fuentes).setOnClickListener(
                v -> startActivity(new Intent(this, FuentesActivity.class)));
        armarPestanas();
    }

    /** Se repite cuando cambia la lista de fuentes. */
    private void armarPestanas() {
        cambiosVistos = fuentes.cambios();
        // Las que siguen conservan lo descargado; las nuevas se descargan al abrir su pestaña.
        descargadas.keySet().retainAll(fuentes.visibles());
        fallos.keySet().retainAll(fuentes.visibles());
        abiertos.clear();
        pestanas.clear();
        LinearLayout barra = findViewById(R.id.pestanas);
        barra.removeAllViews();
        for (String t : fuentes.temas()) {
            TextView pestana = (TextView) getLayoutInflater().inflate(R.layout.pestana, barra, false);
            pestana.setText(t);
            pestana.setOnClickListener(v -> elegir(t));
            barra.addView(pestana);
            pestanas.put(t, pestana);
        }
        String pedido = fuentes.tomarTemaPorAbrir();
        if (pestanas.containsKey(pedido)) {
            tema = pedido;
        } else if (!pestanas.containsKey(tema)) {
            tema = fuentes.temas().get(0);
        }
        elegir(tema);
        View elegida = pestanas.get(tema);
        elegida.post(() -> elegida.requestRectangleOnScreen(
                new Rect(0, 0, elegida.getWidth(), elegida.getHeight()), true));
    }

    @Override
    protected void onDestroy() {
        hilos.shutdownNow();
        if (isFinishing()) {
            traductor.cerrar();
        }
        super.onDestroy();
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (cambiosVistos != fuentes.cambios()) {
            armarPestanas();
        }
        // Puede haber traducciones nuevas hechas al leer un artículo.
        adaptador.notifyDataSetChanged();
    }

    @Override
    protected void onStop() {
        super.onStop();
        // No usa "hilos" porque al cerrar la pantalla se interrumpen.
        new Thread(() -> {
            try {
                almacen.guardarTraducciones();
            } catch (IOException e) {
                // Se volverán a traducir la próxima vez.
            }
        }).start();
    }

    private void elegirQueActualizar() {
        PopupMenu menu = new PopupMenu(this, actualizar);
        menu.getMenu().add(R.string.actualizar_pestana).setOnMenuItemClickListener(opcion -> {
            actualizar(tema);
            return true;
        });
        menu.getMenu().add(R.string.actualizar_todo).setOnMenuItemClickListener(opcion -> {
            for (String t : fuentes.temas()) {
                actualizar(t);
            }
            return true;
        });
        menu.show();
    }

    private void elegir(String nuevo) {
        tema = nuevo;
        pestanas.forEach((t, pestana) -> pestana.setSelected(t.equals(nuevo)));
        lista.setSelection(0);
        mostrar();
        if (!abiertos.contains(nuevo)) {
            actualizar(nuevo);
        }
    }

    /** La primera vez pone antes las noticias guardadas, para que se vean mientras tanto. */
    private void actualizar(String elegido) {
        if (!abiertos.add(elegido)) {
            descargar(elegido);
            return;
        }
        List<Fuente> lista = fuentes.visibles();
        hilos.execute(() -> {
            Map<Fuente, List<Noticia>> guardadas = new HashMap<>();
            for (Fuente f : lista) {
                if (f.tema.equals(elegido) && f.rss != null) {
                    guardadas.put(f, almacen.guardadas(f));
                }
            }
            runOnUiThread(() -> {
                if (isDestroyed()) {
                    return;
                }
                guardadas.values().removeIf(List::isEmpty);
                guardadas.forEach(descargadas::putIfAbsent);
                descargar(elegido);
            });
        });
    }

    private void descargar(String elegido) {
        for (Fuente fuente : fuentes.visibles()) {
            if (!fuente.tema.equals(elegido) || fuente.rss == null || !pendientes.add(fuente)) {
                continue;
            }
            hilos.execute(() -> {
                List<Noticia> nuevas = null;
                String fallo = null;
                try {
                    nuevas = Descargador.descargar(fuente);
                    // Algunos RSS llegan vacíos ciertos días (arXiv); se deja lo anterior.
                    if (!nuevas.isEmpty()) {
                        almacen.guardar(fuente, nuevas);
                    }
                } catch (IOException | XmlPullParserException e) {
                    fallo = Errores.explicar(this, e);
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
            if (!nuevas.isEmpty()) {
                descargadas.put(fuente, nuevas);
            }
            fallos.remove(fuente);
        } else {
            fallos.put(fuente, fallo);
        }
        mostrar();
    }

    private void mostrar() {
        List<Noticia> noticias = new ArrayList<>();
        List<Noticia> enlaces = new ArrayList<>();
        StringBuilder avisos = new StringBuilder();
        String sinInternet = getString(R.string.sin_internet);
        boolean desconectado = false;
        long guardadas = 0;
        for (Fuente f : fuentes.visibles()) {
            if (!f.tema.equals(tema)) {
                continue;
            }
            String fallo = fallos.get(f);
            if (sinInternet.equals(fallo)) {
                desconectado = true;
                guardadas = Math.max(guardadas, almacen.guardadaEn(f));
            } else if (fallo != null) {
                avisos.append('\n').append(f.nombre).append(": ").append(fallo);
            }
            noticias.addAll(descargadas.getOrDefault(f, List.of()));
            if (f.rss == null || fallo != null && !descargadas.containsKey(f)) {
                enlaces.add(new Noticia(f, getString(R.string.abrir_sitio), f.sitio, null, ""));
            }
        }
        noticias.sort(Comparator.comparing(
                (Noticia n) -> n.fecha == null ? Instant.EPOCH : n.fecha).reversed());
        String resumen;
        if (!pendientes.isEmpty()) {
            resumen = getString(R.string.descargando, pendientes.size());
        } else if (desconectado && guardadas > 0) {
            resumen = getString(R.string.resumen_guardadas, noticias.size(), hace(guardadas));
        } else if (desconectado) {
            resumen = getString(R.string.nada_guardado);
        } else {
            resumen = getString(R.string.resumen, noticias.size());
        }
        estado.setText(resumen + avisos);
        actualizar.setEnabled(pendientes.isEmpty());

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
        for (Fuente f : fuentes.visibles()) {
            if (f.tema.equals(tema) && f.rss != null) {
                faltan.addAll(f.idioma.modelos);
            }
        }
        faltan.removeIf(m -> m.instalado(traductor.carpetaModelos()));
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
                File carpeta = traductor.carpetaModelos();
                carpeta.mkdirs();
                for (Modelo m : faltan) {
                    for (int i = 0; i < Modelo.PARTES.length; i++) {
                        File archivo = m.archivo(carpeta, i);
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
                fallo = Errores.explicar(this, e);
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
        if (traduciendo || isDestroyed()) {
            return;
        }
        Idioma idioma = null;
        List<String> tanda = new ArrayList<>();
        for (Noticia n : visibles) {
            Idioma suyo = n.fuente.idioma;
            if (n.fecha == null && n.enlace.equals(n.fuente.sitio)
                    || suyo.modelos.isEmpty()
                    || idioma != null && idioma != suyo
                    || almacen.traduccion(n.titulo) != null
                    || !traductor.puede(suyo)) {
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
        traduciendo = true;
        traductor.traducir(idioma, tanda, false, traducidos -> {
            traduciendo = false;
            for (int i = 0; i < tanda.size(); i++) {
                almacen.traducido(tanda.get(i), traducidos.get(i));
            }
            adaptador.notifyDataSetChanged();
            traducirSiguientes();
        }, motivo -> {
            traduciendo = false;
            Toast.makeText(this, getString(R.string.traduccion_fallo, motivo),
                    Toast.LENGTH_LONG).show();
        });
    }

    private void abrir(Noticia noticia) {
        if (noticia.texto.isEmpty()) {
            Navegador.abrir(this, noticia.enlace);
        } else {
            startActivity(ArticuloActivity.abrir(this, noticia, origen(noticia)));
        }
    }

    private static CharSequence hace(long milisegundos) {
        return DateUtils.getRelativeTimeSpanString(milisegundos, System.currentTimeMillis(),
                DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE);
    }

    private static String origen(Noticia noticia) {
        String origen = noticia.fuente.nombre + " · " + noticia.fuente.idioma.nombre;
        return noticia.fecha == null
                ? origen
                : origen + " · " + DateUtils.getRelativeTimeSpanString(
                        noticia.fecha.toEpochMilli(),
                        System.currentTimeMillis(),
                        DateUtils.MINUTE_IN_MILLIS);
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
            ((TextView) fila.findViewById(R.id.origen)).setText(origen(noticia));
            String traducido = almacen.traduccion(noticia.titulo);
            ((TextView) fila.findViewById(R.id.titulo))
                    .setText(traducido == null ? noticia.titulo : traducido);
            TextView original = fila.findViewById(R.id.original);
            original.setText(noticia.titulo);
            original.setVisibility(traducido == null ? View.GONE : View.VISIBLE);
            return fila;
        }
    }
}
