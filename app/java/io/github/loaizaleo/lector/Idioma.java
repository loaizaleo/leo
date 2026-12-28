package io.github.loaizaleo.lector;

import java.util.List;

/** Los idiomas de las fuentes. Los que no son inglés se traducen pasando por el inglés. */
enum Idioma {
    ESPANOL("en español"),
    INGLES("en inglés", Modelo.INGLES_ESPANOL),
    RUSO("en ruso", Modelo.RUSO_INGLES, Modelo.INGLES_ESPANOL),
    CHINO("en chino", Modelo.CHINO_INGLES, Modelo.INGLES_ESPANOL),
    ALEMAN("en alemán", Modelo.ALEMAN_INGLES, Modelo.INGLES_ESPANOL),
    FRANCES("en francés", Modelo.FRANCES_INGLES, Modelo.INGLES_ESPANOL);

    final String nombre;
    /** Los modelos que hacen falta para llegar al español, en orden. */
    final List<Modelo> modelos;

    Idioma(String nombre, Modelo... modelos) {
        this.nombre = nombre;
        this.modelos = List.of(modelos);
    }
}
