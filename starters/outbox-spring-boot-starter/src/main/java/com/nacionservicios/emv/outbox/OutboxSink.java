package com.nacionservicios.emv.outbox;

/** Entrega un mensaje al broker. Si lanza, el relay lo reintenta; debe ser seguro ante duplicados (at-least-once). */
@FunctionalInterface
public interface OutboxSink {

    void send(OutboxMessage message) throws Exception;
}
