package com.nacionservicios.emv.saga;

/** Fallo de negocio de un paso (por ejemplo, sin stock): no se reintenta, dispara la compensacion. Cualquier otra excepcion es transitoria. */
public class SagaStepFailedException extends RuntimeException {

    public SagaStepFailedException(String message) {
        super(message);
    }

    public SagaStepFailedException(String message, Throwable cause) {
        super(message, cause);
    }
}
