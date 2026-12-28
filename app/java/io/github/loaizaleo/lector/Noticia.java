package io.github.loaizaleo.lector;

import java.time.Instant;

final class Noticia {
    final Fuente fuente;
    final String titulo;
    final String enlace;
    /** Null si el sitio no da una fecha que se pueda leer. */
    final Instant fecha;

    Noticia(Fuente fuente, String titulo, String enlace, Instant fecha) {
        this.fuente = fuente;
        this.titulo = titulo;
        this.enlace = enlace;
        this.fecha = fecha;
    }
}
