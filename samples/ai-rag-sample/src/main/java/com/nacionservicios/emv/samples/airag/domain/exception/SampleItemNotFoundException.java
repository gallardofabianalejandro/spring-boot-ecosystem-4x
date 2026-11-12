package com.nacionservicios.emv.samples.airag.domain.exception;

/** Ejemplo de excepción de dominio -- reemplazar por excepciones específicas del negocio real. */
public class SampleItemNotFoundException extends RuntimeException {

    public SampleItemNotFoundException(String id) {
        super("SampleItem no encontrado: " + id);
    }
}
