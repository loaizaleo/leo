package io.github.loaizaleo.lector;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Insets;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.TextView;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Muestra el texto que el sitio envió en su RSS, traducido si están los idiomas. */
public final class ArticuloActivity extends Activity {
    private static final int PARRAFOS_POR_TANDA = 2;

    private Almacen almacen;
    private Traductor traductor;
    private Idioma idioma;
    private String titulo;
    private String[] parrafos;
    private boolean verOriginal;

    static Intent abrir(Context contexto, Noticia noticia, String origen) {
        return new Intent(contexto, ArticuloActivity.class)
                .putExtra("idioma", noticia.fuente.idioma.name())
                .putExtra("origen", origen)
                .putExtra("titulo", noticia.titulo)
                .putExtra("enlace", noticia.enlace)
                .putExtra("texto", noticia.texto);
    }

    @Override
    protected void onCreate(Bundle guardado) {
        super.onCreate(guardado);
        setContentView(R.layout.articulo);
        almacen = Almacen.de(this);
        traductor = Traductor.de(this);
        Intent datos = getIntent();
        idioma = Idioma.valueOf(datos.getStringExtra("idioma"));
        titulo = datos.getStringExtra("titulo");
        parrafos = datos.getStringExtra("texto").split("\n+");

        findViewById(R.id.raiz).setOnApplyWindowInsetsListener((vista, bordes) -> {
            Insets b = bordes.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            vista.setPadding(b.left, b.top, b.right, b.bottom);
            return WindowInsets.CONSUMED;
        });
        ((TextView) findViewById(R.id.origen)).setText(datos.getStringExtra("origen"));
        findViewById(R.id.abrir_original).setOnClickListener(
                v -> Navegador.abrir(this, datos.getStringExtra("enlace")));
        findViewById(R.id.cambiar_idioma).setOnClickListener(v -> {
            verOriginal = !verOriginal;
            mostrar();
        });
        mostrar();
        if (idioma != Idioma.ESPANOL) {
            ((TextView) findViewById(R.id.nota)).append("\n\n" + getString(R.string.nota_traducir));
        }
        if (idioma.modelos.isEmpty()) {
            return;
        }
        if (traductor.puede(idioma)) {
            traducirSiguientes();
        } else {
            findViewById(R.id.falta_idioma).setVisibility(View.VISIBLE);
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        new Thread(() -> {
            try {
                almacen.guardarTraducciones();
            } catch (IOException e) {
                // Se volverán a traducir la próxima vez.
            }
        }).start();
    }

    private void traducirSiguientes() {
        List<String> tanda = new ArrayList<>();
        if (almacen.traduccion(titulo) == null) {
            tanda.add(titulo);
        }
        for (String p : parrafos) {
            if (tanda.size() < PARRAFOS_POR_TANDA && !p.isBlank()
                    && almacen.traduccion(p) == null) {
                tanda.add(p);
            }
        }
        if (tanda.isEmpty() || isDestroyed()) {
            return;
        }
        traductor.traducir(idioma, tanda, true, traducidos -> {
            for (int i = 0; i < tanda.size(); i++) {
                almacen.traducido(tanda.get(i), traducidos.get(i));
            }
            mostrar();
            traducirSiguientes();
        }, motivo -> ((TextView) findViewById(R.id.nota)).setText(
                getString(R.string.traduccion_fallo, motivo)));
    }

    private void mostrar() {
        boolean hayTraduccion = almacen.traduccion(titulo) != null;
        StringBuilder texto = new StringBuilder();
        for (String p : parrafos) {
            hayTraduccion |= almacen.traduccion(p) != null;
            texto.append(texto.length() == 0 ? "" : "\n\n").append(enIdioma(p));
        }
        ((TextView) findViewById(R.id.titulo)).setText(enIdioma(titulo));
        ((TextView) findViewById(R.id.texto)).setText(texto);
        Button cambiar = findViewById(R.id.cambiar_idioma);
        cambiar.setVisibility(hayTraduccion ? View.VISIBLE : View.GONE);
        cambiar.setText(verOriginal ? R.string.ver_espanol : R.string.ver_original);
    }

    private String enIdioma(String original) {
        String traducido = verOriginal ? null : almacen.traduccion(original);
        return traducido == null ? original : traducido;
    }
}
