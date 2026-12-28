package io.github.loaizaleo.lector;

import android.annotation.SuppressLint;
import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.webkit.JavascriptInterface;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONArray;
import org.json.JSONException;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Traduce dentro del teléfono con el motor Bergamot, en un WebView oculto y sin internet:
 * la única página que puede abrir es la que trae la app. Se usa desde el hilo principal
 * y atiende los pedidos de a uno.
 */
final class Traductor {
    /** Una dirección que no existe en internet (".invalid" está reservado para eso). */
    private static final String SITIO = "traductor.invalid";

    private static Traductor unico;

    private final Context contexto;
    private final File modelos;
    private final Deque<Pedido> pedidos = new ArrayDeque<>();
    private Pedido actual;
    private WebView web;
    private boolean paginaLista;

    /** Hay uno solo para toda la app, porque el motor ocupa mucha memoria. */
    static Traductor de(Context contexto) {
        if (unico == null) {
            unico = new Traductor(contexto.getApplicationContext());
        }
        return unico;
    }

    private Traductor(Context contexto) {
        this.contexto = contexto;
        this.modelos = new File(contexto.getFilesDir(), "modelos");
    }

    File carpetaModelos() {
        return modelos;
    }

    /** Si ya están en el teléfono los modelos para pasar de ese idioma al español. */
    boolean puede(Idioma idioma) {
        return idioma.modelos.stream().allMatch(m -> m.instalado(modelos));
    }

    /** Los pedidos urgentes pasan adelante de los que están esperando. */
    void traducir(Idioma idioma, List<String> textos, boolean urgente,
            Consumer<List<String>> alTerminar, Consumer<String> alFallar) {
        Pedido pedido = new Pedido(idioma, textos, alTerminar, alFallar);
        if (urgente) {
            pedidos.addFirst(pedido);
        } else {
            pedidos.addLast(pedido);
        }
        atender();
    }

    void cerrar() {
        pedidos.clear();
        actual = null;
        if (web != null) {
            web.destroy();
            web = null;
        }
    }

    private void atender() {
        if (actual != null || pedidos.isEmpty()) {
            return;
        }
        if (web == null) {
            abrir();
        }
        if (!paginaLista) {
            return;
        }
        actual = pedidos.removeFirst();
        JSONArray pares = new JSONArray();
        for (Modelo modelo : actual.idioma.modelos) {
            pares.put(modelo.par);
        }
        web.evaluateJavascript("window.traducir ? traducir(" + pares + ","
                + new JSONArray(actual.textos)
                + ") : Puente.fallo('no se pudo abrir el motor')", null);
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void abrir() {
        paginaLista = false;
        web = new WebView(contexto);
        WebSettings ajustes = web.getSettings();
        ajustes.setJavaScriptEnabled(true);
        ajustes.setBlockNetworkLoads(true);
        ajustes.setAllowContentAccess(false);
        ajustes.setAllowFileAccess(false);
        web.addJavascriptInterface(new Puente(), "Puente");
        web.setWebViewClient(new Cliente());
        web.loadUrl("https://" + SITIO + "/index.html");
    }

    private void terminar(List<String> traducidos, String fallo) {
        Pedido pedido = actual;
        actual = null;
        if (pedido != null) {
            if (traducidos != null) {
                pedido.alTerminar.accept(traducidos);
            } else {
                pedido.alFallar.accept(fallo);
            }
        }
        atender();
    }

    private static final class Pedido {
        final Idioma idioma;
        final List<String> textos;
        final Consumer<List<String>> alTerminar;
        final Consumer<String> alFallar;

        Pedido(Idioma idioma, List<String> textos,
                Consumer<List<String>> alTerminar, Consumer<String> alFallar) {
            this.idioma = idioma;
            this.textos = textos;
            this.alTerminar = alTerminar;
            this.alFallar = alFallar;
        }
    }

    /** Lo único que la página del motor puede pedirle a la app. */
    private final class Puente {
        /** WebView.post no sirve aquí: en una vista oculta los mensajes nunca llegan. */
        private final Handler principal = new Handler(Looper.getMainLooper());

        @JavascriptInterface
        public void listo(String json) {
            List<String> traducidos = new ArrayList<>();
            try {
                JSONArray lista = new JSONArray(json);
                for (int i = 0; i < lista.length(); i++) {
                    traducidos.add(lista.getString(i));
                }
            } catch (JSONException e) {
                fallo(e.getMessage());
                return;
            }
            principal.post(() -> terminar(traducidos, null));
        }

        @JavascriptInterface
        public void fallo(String motivo) {
            principal.post(() -> terminar(null, motivo));
        }
    }

    private final class Cliente extends WebViewClient {
        @Override
        public void onPageFinished(WebView vista, String direccion) {
            paginaLista = true;
            atender();
        }

        @Override
        public boolean shouldOverrideUrlLoading(WebView vista, WebResourceRequest pedido) {
            return true;
        }

        /** Entrega los archivos de la app y los modelos; todo lo demás se rechaza. */
        @Override
        public WebResourceResponse shouldInterceptRequest(WebView vista, WebResourceRequest pedido) {
            Uri direccion = pedido.getUrl();
            String ruta = direccion.getPath();
            if (SITIO.equals(direccion.getHost()) && ruta != null) {
                try {
                    return new WebResourceResponse(tipo(ruta), "utf-8", leer(ruta));
                } catch (IOException e) {
                    // Sigue abajo: se responde que no existe.
                }
            }
            return new WebResourceResponse("text/plain", "utf-8", 404, "No existe", Map.of(),
                    new ByteArrayInputStream(new byte[0]));
        }

        @Override
        public boolean onRenderProcessGone(WebView vista, RenderProcessGoneDetail detalle) {
            vista.destroy();
            web = null;
            terminar(null, contexto.getString(R.string.sin_memoria));
            return true;
        }

        private InputStream leer(String ruta) throws IOException {
            if (ruta.startsWith("/modelos/")) {
                for (Modelo modelo : Modelo.values()) {
                    for (int i = 0; i < Modelo.PARTES.length; i++) {
                        File archivo = modelo.archivo(modelos, i);
                        if (ruta.equals("/modelos/" + archivo.getName())) {
                            return new FileInputStream(archivo);
                        }
                    }
                }
                throw new IOException(ruta);
            }
            return contexto.getAssets().open("traductor" + ruta);
        }

        private String tipo(String ruta) {
            if (ruta.endsWith(".html")) {
                return "text/html";
            }
            if (ruta.endsWith(".js")) {
                return "text/javascript";
            }
            return ruta.endsWith(".wasm") ? "application/wasm" : "application/octet-stream";
        }
    }
}
