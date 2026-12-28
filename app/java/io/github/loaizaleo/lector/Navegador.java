package io.github.loaizaleo.lector;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

final class Navegador {
    private Navegador() {}

    static void abrir(Activity pantalla, String enlace) {
        try {
            pantalla.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(enlace))
                    .addCategory(Intent.CATEGORY_BROWSABLE));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(pantalla, R.string.sin_navegador, Toast.LENGTH_LONG).show();
        }
    }
}
