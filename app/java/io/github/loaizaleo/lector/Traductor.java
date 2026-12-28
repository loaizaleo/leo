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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Traduce dentro del teléfono con el motor Bergamot, en un WebView oculto y sin internet:
 * la única página que puede abrir es la que trae la app. Se usa desde el hilo principal
 * y atiende un pedido a la vez.
 */
final class Traductor {
    /** Una dirección que no existe en internet (".invalid" está reservado para eso). */
    private static final String SITIO = "traductor.invalid";

    private final Context contexto;
    private final File modelos;
    private WebView web;
    private String enEspera;
    private Consumer<List<String>> alTerminar;
    private Consumer<String> alFallar;

    Traductor(Context contexto, File modelos) {
        this.contexto = contexto;
        this.modelos = modelos;
    }

    boolean ocupado() {
        return alTerminar != null;
    }

    void traducir(Idioma idioma, List<String> textos,
            Consumer<List<String>> alTerminar, Consumer<String> alFallar) {
        this.alTerminar = alTerminar;
        this.alFallar = alFallar;
        JSONArray pares = new JSONArray();
        for (Modelo modelo : idioma.modelos) {
            pares.put(modelo.par);
        }
        String orden = "window.traducir ? traducir(" + pares + "," + new JSONArray(textos)
                + ") : Puente.fallo('no se pudo abrir el motor')";
        if (web == null) {
            enEspera = orden;
            abrir();
        } else {
            web.evaluateJavascript(orden, null);
        }
    }

    void cerrar() {
        alTerminar = null;
        alFallar = null;
        if (web != null) {
            web.destroy();
            web = null;
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void abrir() {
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
        Consumer<List<String>> terminar = alTerminar;
        Consumer<String> fallar = alFallar;
        alTerminar = null;
        alFallar = null;
        if (traducidos != null && terminar != null) {
            terminar.accept(traducidos);
        } else if (fallo != null && fallar != null) {
            fallar.accept(fallo);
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
            if (enEspera != null) {
                vista.evaluateJavascript(enEspera, null);
                enEspera = null;
            }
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
