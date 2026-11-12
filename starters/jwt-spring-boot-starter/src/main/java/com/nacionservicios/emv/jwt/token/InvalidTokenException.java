package com.nacionservicios.emv.jwt.token;

/** Token ausente, mal formado, vencido, de otro emisor/firma o del tipo equivocado. */
public class InvalidTokenException extends RuntimeException {

    public InvalidTokenException(String message) {
        super(message);
    }

    public InvalidTokenException(String message, Throwable cause) {
        super(message, cause);
    }
}
