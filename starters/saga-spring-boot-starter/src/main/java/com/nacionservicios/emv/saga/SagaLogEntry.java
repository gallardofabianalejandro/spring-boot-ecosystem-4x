package com.nacionservicios.emv.saga;

/** Una linea del historial: paso, tipo (EXECUTE, COMPENSATE, SIGNAL, TIMEOUT) y resultado (OK, FAILED, RETRY, WAITING). */
public record SagaLogEntry(String step, String kind, String outcome) {
}
