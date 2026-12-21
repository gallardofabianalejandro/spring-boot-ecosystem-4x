package com.nacionservicios.emv.saga;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Lo que recibe un paso o una compensacion: la saga, el paso, los datos actuales y, al compensar, el motivo del fallo. */
public record SagaContext<D>(UUID sagaId, String step, D data, String failure, List<Runnable> commitActions) {

    public SagaContext(UUID sagaId, String step, D data) {
        this(sagaId, step, data, null);
    }

    public SagaContext(UUID sagaId, String step, D data, String failure) {
        this(sagaId, step, data, failure, new ArrayList<>());
    }

    /** Clave estable por saga y paso: usarla hacia el servicio o proveedor para que re-ejecutar el paso no duplique el efecto. */
    public String idempotencyKey() {
        return sagaId + ":" + step;
    }

    /**
     * Escritura local (por ejemplo un evento en el outbox) que se confirma en la misma transaccion que el avance de la
     * saga. No corre si el paso falla ni si otro trabajador retomo la saga; si ella falla, el paso se reintenta.
     */
    public void onCommit(Runnable action) {
        commitActions.add(action);
    }
}
