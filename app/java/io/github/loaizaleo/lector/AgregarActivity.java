package io.github.loaizaleo.lector;

import android.app.Activity;
import android.graphics.Insets;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsets;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Busca el RSS de un sitio y lo agrega a una pestaña. */
public final class AgregarActivity extends Activity {
    private static final int TITULARES_DE_MUESTRA = 3;

    private Fuentes fuentes;
    private Buscador.Hallazgo hallazgo;
    private List<String> temas;

    @Override
    protected void onCreate(Bundle guardado) {
        super.onCreate(guardado);
        setContentView(R.layout.agregar);
        fuentes = Fuentes.de(this);
        findViewById(R.id.raiz).setOnApplyWindowInsetsListener((vista, bordes) -> {
            Insets b = bordes.getInsets(WindowInsets.Type.systemBars()
                    | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
            vista.setPadding(b.left, b.top, b.right, b.bottom);
            return WindowInsets.CONSUMED;
        });

        List<String> idiomas = new ArrayList<>();
        for (Idioma i : Idioma.values()) {
            idiomas.add(i.nombre);
        }
        llenar(R.id.idioma, idiomas);
        temas = fuentes.todosLosTemas();
        List<String> opciones = new ArrayList<>(temas);
        opciones.add(getString(R.string.pestana_nueva));
        llenar(R.id.tema, opciones);
        Spinner tema = findViewById(R.id.tema);
        tema.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> lista, View vista, int posicion, long id) {
                findViewById(R.id.tema_nuevo).setVisibility(
                        posicion == temas.size() ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onNothingSelected(AdapterView<?> lista) {}
        });

        findViewById(R.id.buscar).setOnClickListener(v -> buscar());
        ((EditText) findViewById(R.id.direccion)).setOnEditorActionListener((v, accion, tecla) -> {
            if (accion == EditorInfo.IME_ACTION_SEARCH) {
                buscar();
                return true;
            }
            return false;
        });
        findViewById(R.id.agregar).setOnClickListener(v -> agregar());
    }

    private void llenar(int id, List<String> opciones) {
        ArrayAdapter<String> adaptador =
                new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, opciones);
        adaptador.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        ((Spinner) findViewById(id)).setAdapter(adaptador);
    }

    private String texto(int id) {
        return ((TextView) findViewById(id)).getText().toString().trim();
    }

    private void avisar(String aviso) {
        ((TextView) findViewById(R.id.aviso)).setText(aviso);
    }

    private void buscar() {
        View boton = findViewById(R.id.buscar);
        if (!boton.isEnabled()) {
            return;
        }
        boton.setEnabled(false);
        findViewById(R.id.resultado).setVisibility(View.GONE);
        getSystemService(InputMethodManager.class)
                .hideSoftInputFromWindow(boton.getWindowToken(), 0);
        avisar(getString(R.string.buscando));
        String escrito = texto(R.id.direccion);
        new Thread(() -> {
            Buscador.Hallazgo encontrado = null;
            String fallo = getString(R.string.sin_rss);
            try {
                encontrado = Buscador.buscar(escrito);
            } catch (IOException e) {
                fallo = getString(R.string.busqueda_fallo, Errores.explicar(this, e));
            }
            Buscador.Hallazgo recibido = encontrado;
            String motivo = fallo;
            runOnUiThread(() -> {
                boton.setEnabled(true);
                if (recibido == null) {
                    avisar(motivo);
                } else {
                    mostrar(recibido);
                }
            });
        }).start();
    }

    private void mostrar(Buscador.Hallazgo recibido) {
        Fuente repetida = fuentes.conRss(recibido.rss);
        if (repetida != null) {
            avisar(getString(fuentes.visible(repetida) ? R.string.repetida : R.string.repetida_oculta,
                    repetida.nombre, repetida.tema));
            return;
        }
        hallazgo = recibido;
        avisar(getString(R.string.encontrado));
        StringBuilder muestra = new StringBuilder();
        for (Noticia n : recibido.noticias.subList(
                0, Math.min(TITULARES_DE_MUESTRA, recibido.noticias.size()))) {
            muestra.append(muestra.length() == 0 ? "• " : "\n• ").append(n.titulo);
        }
        ((TextView) findViewById(R.id.muestra)).setText(muestra);
        ((TextView) findViewById(R.id.rss)).setText(
                getString(R.string.se_conectara, recibido.rss));
        ((EditText) findViewById(R.id.nombre)).setText(recibido.nombre);
        ((Spinner) findViewById(R.id.idioma)).setSelection(recibido.idioma.ordinal());
        findViewById(R.id.resultado).setVisibility(View.VISIBLE);
    }

    private void agregar() {
        int elegido = ((Spinner) findViewById(R.id.tema)).getSelectedItemPosition();
        String tema = elegido < temas.size() ? temas.get(elegido) : texto(R.id.tema_nuevo);
        String nombre = texto(R.id.nombre);
        if (tema.isEmpty() || nombre.isEmpty()) {
            avisar(getString(R.string.faltan_nombres));
            return;
        }
        for (String t : temas) {
            // "ciencia" y "Ciencia" son la misma pestaña.
            tema = t.equalsIgnoreCase(tema) ? t : tema;
        }
        Idioma idioma = Idioma.values()[
                ((Spinner) findViewById(R.id.idioma)).getSelectedItemPosition()];
        try {
            fuentes.agregar(Fuente.propia(tema, nombre, idioma, hallazgo.sitio, hallazgo.rss));
            setResult(RESULT_OK);
            finish();
        } catch (IOException e) {
            avisar(getString(R.string.no_se_guardo, e.getMessage()));
        }
    }
}
