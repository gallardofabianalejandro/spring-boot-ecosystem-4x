package ${package}.api.web;

/** Enlace del menu que aporta cada pantalla: un bean por entidad, sin editar el layout. */
public interface NavEntry {

    String label();

    String path();
}
