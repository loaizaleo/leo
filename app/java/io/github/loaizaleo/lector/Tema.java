package io.github.loaizaleo.lector;

/** Las pestañas, en el orden en que aparecen. */
enum Tema {
    INVESTIGACION("Investigación"),
    LITERATURA("Literatura"),
    EDUCACION("IA y educación"),
    INDIA("India"),
    COLOMBIA("Colombia"),
    RUSIA("Rusia"),
    ASIA("China y Asia"),
    MUNDO("Europa y mundo"),
    ESPANOL("Español");

    final String nombre;

    Tema(String nombre) {
        this.nombre = nombre;
    }
}
