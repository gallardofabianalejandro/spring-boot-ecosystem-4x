package com.nacionservicios.emv.saga;

import java.util.UUID;

/** Lo que recibe un paso o una compensacion: la saga, el paso y los datos actuales. */
public record SagaContext<D>(UUID sagaId, String step, D data) {

    /** Clave estable por saga y paso: usarla hacia el servicio o proveedor para que re-ejecutar el paso no duplique el efecto. */
    public String idempotencyKey() {
        return sagaId + ":" + step;
    }
}
