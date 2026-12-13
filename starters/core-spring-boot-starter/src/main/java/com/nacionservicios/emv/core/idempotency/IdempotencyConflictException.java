package com.nacionservicios.emv.core.idempotency;

/** La misma clave de idempotencia llego con otro contenido; la capa web suele mapearla a 422. */
public class IdempotencyConflictException extends RuntimeException {

    public IdempotencyConflictException(String key) {
        super("La clave de idempotencia " + key + " ya se uso con otro contenido");
    }
}
