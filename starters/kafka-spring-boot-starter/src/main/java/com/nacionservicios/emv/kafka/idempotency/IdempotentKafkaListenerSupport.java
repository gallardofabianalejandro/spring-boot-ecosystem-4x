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

    public String keyOf(ConsumerRecord<?, ?> record) {
        return IdempotencyKeyGenerator.of(record.topic(), String.valueOf(record.partition()), String.valueOf(record.offset()));
    }
}
