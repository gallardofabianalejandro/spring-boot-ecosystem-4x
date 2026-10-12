package com.nacionservicios.emv.kafka.idempotency;

import com.nacionservicios.emv.core.idempotency.IdempotencyKeyGenerator;
import com.nacionservicios.emv.core.idempotency.IdempotencyStore;
import org.apache.kafka.clients.consumer.ConsumerRecord;

import java.time.Duration;

/**
 * Helper utilitario (no un aspecto) para decidir si un {@link ConsumerRecord}
 * ya fue procesado. La clave se arma con topic+partition+offset —
 * deterministica, nunca UUID random. Uso recomendado con ack manual:
 *
 * <pre>{@code
 * if (!support.shouldProcess(store, record)) {
 *     acknowledgment.acknowledge();
 *     return;
 * }
 * // procesar...
 * store.markCompleted(key);
 * acknowledgment.acknowledge();
 * }</pre>
 */
public class IdempotentKafkaListenerSupport {

    private static final Duration DEFAULT_TTL = Duration.ofMinutes(10);

    public boolean shouldProcess(IdempotencyStore store, ConsumerRecord<?, ?> record) {
        return shouldProcess(store, record, DEFAULT_TTL);
    }

    public boolean shouldProcess(IdempotencyStore store, ConsumerRecord<?, ?> record, Duration ttl) {
        String key = keyOf(record);
        return store.tryAcquire(key, ttl);
    }

    /**
     * Variante para una identidad de negocio (no la coordenada del broker).
     * Necesaria cuando el productor puede republicar el mismo evento en otro
     * offset: en ese caso la clave debe salir del dominio, no del topic.
     * Espejo de {@code IdempotentPubsubAckSupport#shouldProcess(store, messageId)}.
     */
    public boolean shouldProcess(IdempotencyStore store, String messageId) {
        return shouldProcess(store, messageId, DEFAULT_TTL);
    }

    public boolean shouldProcess(IdempotencyStore store, String messageId, Duration ttl) {
        return store.tryAcquire(keyOf(messageId), ttl);
    }

    public String keyOf(ConsumerRecord<?, ?> record) {
        return IdempotencyKeyGenerator.of(record.topic(), String.valueOf(record.partition()), String.valueOf(record.offset()));
    }

    /** Clave determinística de una identidad arbitraria (id de negocio, business key). */
    public String keyOf(String messageId) {
        if (messageId == null || messageId.isBlank()) {
            throw new IllegalArgumentException("messageId no puede ser null o vacío");
        }
        return IdempotencyKeyGenerator.of(messageId);
    }
}
