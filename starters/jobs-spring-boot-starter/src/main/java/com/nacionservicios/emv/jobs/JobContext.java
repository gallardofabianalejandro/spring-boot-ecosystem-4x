package com.nacionservicios.emv.jobs;

import java.util.UUID;

/** Lo que recibe el handler: el trabajo, su carga y el numero de intento (desde 1). */
public record JobContext(UUID id, String type, String payload, int attempt) {

    /** Clave estable por trabajo: usarla hacia un tercero para que reejecutar el trabajo no duplique el efecto. */
    public String idempotencyKey() {
        return type + ":" + id;
    }
}
