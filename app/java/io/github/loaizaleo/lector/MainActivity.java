package io.github.loaizaleo.lector;

import android.app.Activity;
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
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import org.xmlpull.v1.XmlPullParserException;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Única pantalla: las noticias de todas las fuentes, de la más nueva a la más vieja. */
public final class MainActivity extends Activity {
    private final ExecutorService hilos = Executors.newFixedThreadPool(Fuente.values().length);
    private final List<Noticia> noticias = new ArrayList<>();
    private final Map<Fuente, String> resultados = new EnumMap<>(Fuente.class);
    private ArrayAdapter<Noticia> adaptador;
    private TextView estado;
    private Button actualizar;

    @Override
    protected void onCreate(Bundle guardado) {
        super.onCreate(guardado);
        setContentView(R.layout.principal);
        estado = findViewById(R.id.estado);
        actualizar = findViewById(R.id.actualizar);
        actualizar.setOnClickListener(v -> actualizar());

        findViewById(R.id.raiz).setOnApplyWindowInsetsListener((vista, bordes) -> {
            Insets b = bordes.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            vista.setPadding(b.left, b.top, b.right, b.bottom);
            return WindowInsets.CONSUMED;
        });

        adaptador = new Adaptador();
        ListView lista = findViewById(R.id.lista);
        lista.setAdapter(adaptador);
        lista.setOnItemClickListener((padre, vista, posicion, id) -> abrir(noticias.get(posicion)));

        actualizar();
    }

    @Override
    protected void onDestroy() {
        hilos.shutdownNow();
        super.onDestroy();
    }

    private void actualizar() {
        actualizar.setEnabled(false);
        resultados.clear();
        estado.setText(R.string.descargando);
        for (Fuente fuente : Fuente.values()) {
            hilos.execute(() -> {
                List<Noticia> nuevas = null;
                String resultado;
                try {
                    nuevas = Descargador.descargar(fuente);
                    resultado = nuevas.size() + " noticias";
                } catch (IOException | XmlPullParserException e) {
                    resultado = "falló (" + explicar(e) + ")";
                }
                List<Noticia> recibidas = nuevas;
                String texto = resultado;
                runOnUiThread(() -> mostrar(fuente, recibidas, texto));
            });
        }
    }

    private static String explicar(Exception e) {
        if (e instanceof UnknownHostException) {
            return "sin internet o sitio no encontrado";
        }
        if (e instanceof SocketTimeoutException) {
            return "el sitio tardó demasiado";
        }
        if (e instanceof XmlPullParserException) {
            return "el sitio no envió un RSS válido";
        }
        return e.getMessage();
    }

    /** Si una fuente falla, se conservan sus noticias anteriores. */
    private void mostrar(Fuente fuente, List<Noticia> nuevas, String resultado) {
        if (nuevas != null) {
            noticias.removeIf(n -> n.fuente == fuente);
            noticias.addAll(nuevas);
            noticias.sort(Comparator.comparing(
                    (Noticia n) -> n.fecha == null ? Instant.EPOCH : n.fecha).reversed());
            adaptador.notifyDataSetChanged();
        }
        resultados.put(fuente, resultado);
        StringBuilder texto = new StringBuilder();
        resultados.forEach((f, r) -> texto.append(f.nombre).append(": ").append(r).append('\n'));
        boolean terminado = resultados.size() == Fuente.values().length;
        texto.append(getString(terminado ? R.string.ayuda : R.string.descargando));
        estado.setText(texto);
        actualizar.setEnabled(terminado);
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
            super(MainActivity.this, R.layout.noticia, noticias);
        }

        @Override
        public View getView(int posicion, View reciclada, ViewGroup padre) {
            View fila = reciclada != null
                    ? reciclada
                    : getLayoutInflater().inflate(R.layout.noticia, padre, false);
            Noticia noticia = noticias.get(posicion);
            String origen = noticia.fuente.nombre + " · " + noticia.fuente.idioma;
            if (noticia.fecha != null) {
                origen += " · " + DateUtils.getRelativeTimeSpanString(
                        noticia.fecha.toEpochMilli(),
                        System.currentTimeMillis(),
                        DateUtils.MINUTE_IN_MILLIS);
            }
            ((TextView) fila.findViewById(R.id.origen)).setText(origen);
            ((TextView) fila.findViewById(R.id.titulo)).setText(noticia.titulo);
            return fila;
        }
    }
}
