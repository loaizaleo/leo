package io.github.loaizaleo.lector;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONException;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** La lista de fuentes: agregar, ocultar, quitar y guardar una copia. */
public final class FuentesActivity extends Activity {
    private static final int AGREGAR = 1;
    private static final int GUARDAR_COPIA = 2;
    private static final int RECUPERAR_COPIA = 3;
    private static final int COPIA_MAXIMA = 1_000_000;

    /** Primero las propias y después las que trae la app. */
    private final List<Fuente> lista = new ArrayList<>();
    private Fuentes fuentes;
    private ArrayAdapter<Fuente> adaptador;

    @Override
    protected void onCreate(Bundle guardado) {
        super.onCreate(guardado);
        setContentView(R.layout.fuentes);
        fuentes = Fuentes.de(this);
        findViewById(R.id.raiz).setOnApplyWindowInsetsListener((vista, bordes) -> {
            Insets b = bordes.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            vista.setPadding(b.left, b.top, b.right, b.bottom);
            return WindowInsets.CONSUMED;
        });
        adaptador = new Adaptador();
        ((ListView) findViewById(R.id.lista)).setAdapter(adaptador);
        findViewById(R.id.agregar).setOnClickListener(
                v -> pedir(new Intent(this, AgregarActivity.class), AGREGAR));
        // Android muestra su selector de archivos; la app solo ve el archivo elegido.
        findViewById(R.id.guardar_copia).setOnClickListener(
                v -> pedir(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("application/json")
                        .putExtra(Intent.EXTRA_TITLE, "lector-de-leo-fuentes.json"),
                        GUARDAR_COPIA));
        findViewById(R.id.recuperar_copia).setOnClickListener(
                v -> pedir(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("*/*"),
                        RECUPERAR_COPIA));
        mostrar();
    }

    private void pedir(Intent pantalla, int pedido) {
        try {
            startActivityForResult(pantalla, pedido);
        } catch (ActivityNotFoundException e) {
            avisar(getString(R.string.sin_archivos));
        }
    }

    @Override
    protected void onActivityResult(int pedido, int resultado, Intent datos) {
        if (resultado != RESULT_OK) {
            return;
        }
        if (pedido == AGREGAR) {
            // Se vuelve a las noticias, en la pestaña de la fuente nueva.
            finish();
        } else if (datos != null && datos.getData() != null) {
            try {
                if (pedido == GUARDAR_COPIA) {
                    guardarCopia(datos.getData());
                } else {
                    recuperarCopia(datos.getData());
                }
            } catch (IOException | SecurityException e) {
                avisar(getString(R.string.no_se_guardo, e.getMessage()));
            }
        }
    }

    private void guardarCopia(Uri archivo) throws IOException {
        // "wt" borra lo que hubiera antes en ese archivo.
        try (OutputStream salida = getContentResolver().openOutputStream(archivo, "wt")) {
            salida.write(fuentes.copia().getBytes(StandardCharsets.UTF_8));
        }
        avisar(getString(R.string.copia_guardada));
    }

    private void recuperarCopia(Uri archivo) throws IOException {
        String copia;
        try (InputStream entrada = getContentResolver().openInputStream(archivo)) {
            copia = new String(entrada.readNBytes(COPIA_MAXIMA), StandardCharsets.UTF_8);
        }
        try {
            avisar(getString(R.string.copia_recuperada, fuentes.recuperar(copia)));
        } catch (JSONException e) {
            avisar(getString(R.string.copia_invalida));
        }
        mostrar();
    }

    private void avisar(String aviso) {
        Toast.makeText(this, aviso, Toast.LENGTH_LONG).show();
    }

    private void mostrar() {
        lista.clear();
        lista.addAll(fuentes.propias());
        lista.addAll(Fuente.INCLUIDAS);
        adaptador.notifyDataSetChanged();
    }

    private void cambiar(Fuente fuente, boolean visible) {
        try {
            fuentes.mostrar(fuente, visible);
        } catch (IOException e) {
            avisar(getString(R.string.no_se_guardo, e.getMessage()));
        }
    }

    private void confirmarQuitar(Fuente fuente) {
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.quitar_titulo, fuente.nombre))
                .setMessage(R.string.quitar_mensaje)
                .setPositiveButton(R.string.quitar, (d, b) -> {
                    try {
                        fuentes.quitar(fuente);
                    } catch (IOException e) {
                        avisar(getString(R.string.no_se_guardo, e.getMessage()));
                    }
                    mostrar();
                })
                .setNegativeButton(R.string.cancelar, null)
                .show();
    }

    private String seccion(Fuente fuente) {
        return fuente.esPropia() ? getString(R.string.agregadas) : fuente.tema;
    }

    private final class Adaptador extends ArrayAdapter<Fuente> {
        Adaptador() {
            super(FuentesActivity.this, R.layout.fuente, lista);
        }

        @Override
        public View getView(int posicion, View reciclada, ViewGroup padre) {
            View fila = reciclada != null
                    ? reciclada
                    : getLayoutInflater().inflate(R.layout.fuente, padre, false);
            Fuente fuente = lista.get(posicion);
            TextView seccion = fila.findViewById(R.id.seccion);
            seccion.setText(seccion(fuente));
            boolean primera = posicion == 0
                    || !seccion(lista.get(posicion - 1)).equals(seccion(fuente));
            seccion.setVisibility(primera ? View.VISIBLE : View.GONE);
            ((TextView) fila.findViewById(R.id.nombre)).setText(fuente.nombre);
            String detalle = fuente.esPropia()
                    ? fuente.tema + " · " + fuente.idioma.nombre
                    : fuente.idioma.nombre;
            ((TextView) fila.findViewById(R.id.detalle)).setText(fuente.rss == null
                    ? detalle + " · " + getString(R.string.solo_enlace)
                    : detalle);
            Switch visible = fila.findViewById(R.id.visible);
            // Las filas se reutilizan: sin esto cambiaría la fuente que estaba antes.
            visible.setOnCheckedChangeListener(null);
            visible.setChecked(fuentes.visible(fuente));
            visible.setContentDescription(getString(R.string.mostrar_fuente, fuente.nombre));
            visible.setOnCheckedChangeListener((v, si) -> cambiar(fuente, si));
            View quitar = fila.findViewById(R.id.quitar);
            quitar.setVisibility(fuente.esPropia() ? View.VISIBLE : View.GONE);
            quitar.setOnClickListener(v -> confirmarQuitar(fuente));
            return fila;
        }
    }
}
