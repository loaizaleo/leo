package io.github.loaizaleo.lector;

import android.content.Context;

import org.xmlpull.v1.XmlPullParserException;

import java.net.SocketTimeoutException;
import java.net.UnknownHostException;

final class Errores {
    private Errores() {}

    /** Dice en español qué falló al descargar. */
    static String explicar(Context contexto, Exception e) {
        if (e instanceof UnknownHostException) {
            return contexto.getString(R.string.sin_internet);
        }
        if (e instanceof SocketTimeoutException) {
            return contexto.getString(R.string.tardo);
        }
        if (e instanceof XmlPullParserException) {
            return contexto.getString(R.string.rss_invalido);
        }
        return e.getMessage();
    }
}
