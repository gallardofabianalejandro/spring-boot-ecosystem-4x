package com.nacionservicios.emv.outbox;

import org.jspecify.annotations.Nullable;

/** Traceparent W3C de la traza actual, o null si no hay. Se guarda con el mensaje para no cortar la traza. */
@FunctionalInterface
public interface TraceparentProvider {

    @Nullable String current();
}
