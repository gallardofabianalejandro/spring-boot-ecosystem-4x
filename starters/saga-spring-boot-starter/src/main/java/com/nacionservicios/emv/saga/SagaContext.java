package com.nacionservicios.emv.saga;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Lo que recibe un paso o una compensacion: la saga, el paso, los datos actuales y, al compensar, el motivo del fallo. */
public final class SagaContext<D> {

    private final UUID sagaId;
    private final String step;
    private final D data;
    private final String failure;
    private final List<Runnable> commitActions = new ArrayList<>();

    public SagaContext(UUID sagaId, String step, D data) {
        this(sagaId, step, data, null);
    }

    public SagaContext(UUID sagaId, String step, D data, String failure) {
        this.sagaId = sagaId;
        this.step = step;
        this.data = data;
        this.failure = failure;
    }

    public UUID sagaId() {
        return sagaId;
    }

    public String step() {
        return step;
    }

    public D data() {
        return data;
    }

    public String failure() {
        return failure;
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

    List<Runnable> commitActions() {
        return commitActions;
    }
}
