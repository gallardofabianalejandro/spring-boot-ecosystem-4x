package com.nacionservicios.emv.jobs;

/**
 * Ejecuta un tipo de trabajo. Debe ser idempotente: si el worker muere o el lease vence, otro retoma el trabajo y lo
 * ejecuta de nuevo. Una excepcion cuenta como intento fallido y se reintenta con backoff.
 */
public interface JobHandler {

    String type();

    void handle(JobContext context);
}
