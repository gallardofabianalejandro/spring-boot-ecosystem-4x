package com.nacionservicios.emv.outbox;

/** Convierte el evento a texto para el outbox. La implementacion por defecto usa el JsonMapper de Boot. */
@FunctionalInterface
public interface PayloadSerializer {

    String serialize(Object event);
}
