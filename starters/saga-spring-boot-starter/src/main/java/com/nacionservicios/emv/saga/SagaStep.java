package com.nacionservicios.emv.saga;

import java.time.Duration;
import java.util.function.Consumer;
import java.util.function.Function;

/** Un paso de la saga. La accion devuelve los datos nuevos (null = sin cambios); {@code awaitTimeout} != null marca un paso que espera una senal. */
public record SagaStep<D>(String name, Function<SagaContext<D>, D> action, Consumer<SagaContext<D>> compensation,
                          Duration awaitTimeout) {

    public boolean awaiting() {
        return awaitTimeout != null;
    }

    public boolean compensable() {
        return compensation != null;
    }
}
