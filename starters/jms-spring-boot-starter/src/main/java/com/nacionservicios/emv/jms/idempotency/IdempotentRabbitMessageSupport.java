package com.nacionservicios.emv.jms.idempotency;

import com.nacionservicios.emv.core.idempotency.IdempotencyKeyGenerator;
import com.nacionservicios.emv.core.idempotency.IdempotencyStore;

import java.time.Duration;

/**
 * Helper utilitario para la rama RabbitMQ (AMQP). Recibe cola + messageId ya
 * extraidos por el consumidor (ej. {@code message.getMessageProperties().getMessageId()}).
 *
 * <pre>{@code
 * if (!support.shouldProcess(store, queue, message.getMessageProperties().getMessageId())) {
 *     return;
 * }
 * }</pre>
 */
public class IdempotentRabbitMessageSupport {

    private static final Duration DEFAULT_TTL = Duration.ofMinutes(10);

    public boolean shouldProcess(IdempotencyStore store, String queue, String rabbitMessageId) {
        return shouldProcess(store, queue, rabbitMessageId, DEFAULT_TTL);
    }

    public boolean shouldProcess(IdempotencyStore store, String queue, String rabbitMessageId, Duration ttl) {
        String key = IdempotencyKeyGenerator.of(queue, rabbitMessageId);
        return store.tryAcquire(key, ttl);
    }
}
