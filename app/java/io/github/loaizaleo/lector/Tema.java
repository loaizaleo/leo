package io.github.loaizaleo.lector;

import java.util.List;

/** Las pestañas que trae la app. Al agregar fuentes se pueden crear otras. */
final class Tema {
    static final String INVESTIGACION = "Investigación";
    static final String LITERATURA = "Literatura";
    static final String EDUCACION = "IA y educación";
    static final String INDIA = "India";
    static final String COLOMBIA = "Colombia";
    static final String RUSIA = "Rusia";
    static final String ASIA = "China y Asia";
    static final String MUNDO = "Europa y mundo";
    static final String ESPANOL = "Español";

    /** En el orden en que aparecen. */
    static final List<String> INCLUIDOS = List.of(
            INVESTIGACION, LITERATURA, EDUCACION, INDIA, COLOMBIA,
            RUSIA, ASIA, MUNDO, ESPANOL);

    private Tema() {}
}
