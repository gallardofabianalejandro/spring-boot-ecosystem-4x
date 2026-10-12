package com.nacionservicios.emv.pubsub.support;

import com.google.cloud.spring.pubsub.support.BasicAcknowledgeablePubsubMessage;
import com.nacionservicios.emv.core.idempotency.IdempotencyKeyGenerator;
import com.nacionservicios.emv.core.idempotency.IdempotencyStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;

/**
 * Helper de idempotencia para Pub/Sub. Utiliza {@code IdempotencyKeyGenerator.of(messageId)}
 * del core-starter para generar una clave determinística, y luego consulta
 * {@code IdempotencyStore.tryAcquire(...)} antes de procesar el mensaje.
 *
 * Se registra como bean (`@ConditionalOnMissingBean`) igual que
 * {@code IdempotentKafkaListenerSupport}, así que la forma recomendada es
 * inyectarlo y usar la API de instancia:
 *
 * <pre>{@code
 * if (!support.shouldProcess(store, message)) {
 *     message.ack();
 *     return;
 * }
 * // procesar...
 * store.markCompleted(support.keyOf(message));
 * }</pre>
 *
 * La API estática original se mantiene sin cambios para el código ya escrito.
 * NUNCA hacer ack hasta confirmar el procesamiento: si el listener tira una
 * excepción antes, el mensaje vuelve a la cola para reintentos.
 */
public class IdempotentPubsubAckSupport {
    private static final Logger log = LoggerFactory.getLogger(IdempotentPubsubAckSupport.class);

    // TTL por defecto para la clave: 10 minutos. Es suficiente para que un mensaje no se reentregue
    // durante el procesamiento normal, pero la marca de "completado" es explícita vía markCompleted().
    private static final Duration DEFAULT_TTL = Duration.ofMinutes(10);

    /**
     * Intenta adquirir la clave de idempotencia del mensaje.
     *
     * @param messageId el ID único del mensaje de Pub/Sub (desde {@code pubsubMessage.getMessageId()})
     * @param store el almacén de idempotencia (debe estar presente en el contexto)
     * @return {@code true} si se pudo procesar (clave adquirida), {@code false} si ya fue procesado
     */
    public static boolean tryProcess(String messageId, IdempotencyStore store) {
        return acquire(messageId, store, DEFAULT_TTL);
    }

    /**
     * Marca el procesamiento como completado (evita reprocesar aunque no haya expirado el TTL).
     * Llamar SOLO después de que el procesamiento fue exitoso (sin lanzar excepciones).
     *
     * @param messageId el ID único del mensaje de Pub/Sub
     * @param store el almacén de idempotencia
     */
    public static void markCompleted(String messageId, IdempotencyStore store) {
        String idempotencyKey = keyFor(messageId);

        store.markCompleted(idempotencyKey);
        log.debug("Procesamiento completado: messageId={}, key={}",
                messageId, idempotencyKey);
    }

    /** Clave determinística del mensaje. Equivalente estático de {@link #keyOf(String)}. */
    public static String keyFor(String messageId) {
        if (messageId == null || messageId.isBlank()) {
            throw new IllegalArgumentException("messageId no puede ser null o vacío");
        }
        return IdempotencyKeyGenerator.of(messageId);
    }

    private static boolean acquire(String messageId, IdempotencyStore store, Duration ttl) {
        String idempotencyKey = keyFor(messageId);

        log.debug("Intentando procesar mensaje idempotente: messageId={}, key={}",
                messageId, idempotencyKey);

        boolean acquired = store.tryAcquire(idempotencyKey, ttl);
        if (!acquired) {
            log.warn("Mensaje ya fue procesado o está siendo procesado, ignorando: messageId={}", messageId);
        }
        return acquired;
    }

    /** API de instancia, espejo de {@code IdempotentKafkaListenerSupport#shouldProcess}. */
    public boolean shouldProcess(IdempotencyStore store, BasicAcknowledgeablePubsubMessage message) {
        return shouldProcess(store, message, DEFAULT_TTL);
    }

    public boolean shouldProcess(IdempotencyStore store, BasicAcknowledgeablePubsubMessage message, Duration ttl) {
        return shouldProcess(store, messageIdOf(message), ttl);
    }

    public boolean shouldProcess(IdempotencyStore store, String messageId) {
        return shouldProcess(store, messageId, DEFAULT_TTL);
    }

    public boolean shouldProcess(IdempotencyStore store, String messageId, Duration ttl) {
        return acquire(messageId, store, ttl);
    }

    public String keyOf(BasicAcknowledgeablePubsubMessage message) {
        return keyFor(messageIdOf(message));
    }

    public String keyOf(String messageId) {
        return keyFor(messageId);
    }

    private String messageIdOf(BasicAcknowledgeablePubsubMessage message) {
        if (message == null || message.getPubsubMessage() == null) {
            throw new IllegalArgumentException("El mensaje de Pub/Sub no puede ser null");
        }
        return message.getPubsubMessage().getMessageId();
    }
}
