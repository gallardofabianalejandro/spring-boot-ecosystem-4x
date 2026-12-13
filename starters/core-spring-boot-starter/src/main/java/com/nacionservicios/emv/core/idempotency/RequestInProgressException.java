package com.nacionservicios.emv.core.idempotency;

/** Hay otra ejecucion con la misma clave en curso; la capa web suele mapearla a 409 con Retry-After. */
public class RequestInProgressException extends RuntimeException {

    public RequestInProgressException(String key) {
        super("Ya hay una solicitud en curso con la clave de idempotencia " + key);
    }
}
