package com.nacionservicios.emv.samples.airag.domain.model;

/**
 * Ejemplo de modelo de dominio -- reemplazar por las entidades reales del
 * negocio. Record inmutable, sin Lombok, sin dependencias externas (regla
 * dura de domain/).
 */
public record SampleItem(String id, String name) {

    public SampleItem {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("id es obligatorio");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("name es obligatorio");
        }
    }
}
