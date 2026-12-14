package com.nacionservicios.emv.core.idempotency;

/** El metodo exige clave de idempotencia y el pedido no trajo el header; la capa web la mapea a 400. */
public class MissingIdempotencyKeyException extends RuntimeException {

    public MissingIdempotencyKeyException(String headerName) {
        super("Falta el header obligatorio " + headerName);
    }
}
