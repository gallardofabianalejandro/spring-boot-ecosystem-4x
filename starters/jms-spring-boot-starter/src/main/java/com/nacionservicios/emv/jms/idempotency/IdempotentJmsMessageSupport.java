package com.nacionservicios.emv.jms.idempotency;

import com.nacionservicios.emv.core.idempotency.IdempotencyKeyGenerator;
import com.nacionservicios.emv.core.idempotency.IdempotencyStore;

import java.time.Duration;

/**
 * Helper utilitario para la rama IBM MQ (JMS). No depende de {@code jakarta.jms.Message}
 * a proposito — recibe destino + JMSMessageID ya extraidos por el consumidor, asi
 * este starter no fuerza una API de mensajeria concreta en el helper.
 *
 * <pre>{@code
 * if (!support.shouldProcess(store, destination, message.getJMSMessageID())) {
 *     return;
 * }
 * }</pre>
 */
public class IdempotentJmsMessageSupport {

    private static final Duration DEFAULT_TTL = Duration.ofMinutes(10);

    public boolean shouldProcess(IdempotencyStore store, String destination, String jmsMessageId) {
        return shouldProcess(store, destination, jmsMessageId, DEFAULT_TTL);
    }

    public boolean shouldProcess(IdempotencyStore store, String destination, String jmsMessageId, Duration ttl) {
        String key = IdempotencyKeyGenerator.of(destination, jmsMessageId);
        return store.tryAcquire(key, ttl);
    }
}
