package io.github.loaizaleo.lector;

import java.util.List;

/** Los idiomas de las fuentes. Los que no son inglés se traducen pasando por el inglés. */
enum Idioma {
    ESPANOL("es", "en español"),
    INGLES("en", "en inglés", Modelo.INGLES_ESPANOL),
    RUSO("ru", "en ruso", Modelo.RUSO_INGLES, Modelo.INGLES_ESPANOL),
    CHINO("zh", "en chino", Modelo.CHINO_INGLES, Modelo.INGLES_ESPANOL),
    ALEMAN("de", "en alemán", Modelo.ALEMAN_INGLES, Modelo.INGLES_ESPANOL),
    FRANCES("fr", "en francés", Modelo.FRANCES_INGLES, Modelo.INGLES_ESPANOL),
    /** Se muestra sin traducir. */
    OTRO("", "en otro idioma");

    /** El código de dos letras que usan los sitios. */
    final String codigo;
    final String nombre;
    /** Los modelos que hacen falta para llegar al español, en orden. */
    final List<Modelo> modelos;

    Idioma(String codigo, String nombre, Modelo... modelos) {
        this.codigo = codigo;
        this.nombre = nombre;
        this.modelos = List.of(modelos);
    }
}
