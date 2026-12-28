package io.github.loaizaleo.lector;

/** Un sitio de noticias. La app solo se conecta a los sitios de esta lista. */
enum Fuente {
    NMAS1("N+1", "en ruso", "https://nplus1.ru/rss"),
    QBITAI("QbitAI", "en chino", "https://www.qbitai.com/feed"),
    XATAKA("Xataka", "en español", "https://www.xataka.com/feedburner.xml");

    final String nombre;
    final String idioma;
    final String direccion;

    Fuente(String nombre, String idioma, String direccion) {
        this.nombre = nombre;
        this.idioma = idioma;
        this.direccion = direccion;
    }
}
