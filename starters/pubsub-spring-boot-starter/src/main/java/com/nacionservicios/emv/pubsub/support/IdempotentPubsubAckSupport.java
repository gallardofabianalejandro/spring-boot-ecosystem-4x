package com.nacionservicios.emv.pubsub.support;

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
 * Flujo:
 * 1. En el listener de Pub/Sub, llamar {@code IdempotentPubsubAckSupport.tryProcess(messageId, store)}
 * 2. Si retorna {@code false}, ignorar el mensaje (ya fue procesado)
 * 3. Si retorna {@code true}, procesar el mensaje
 * 4. Al finalizar sin error, llamar {@code markCompleted(messageId, store)} para marcar como completado
 * 5. Nunca hacer ack manual: Pub/Sub lo hace automáticamente tras el procesamiento
 *
 * NUNCA hacer ack hasta confirmar {@code markCompleted()}. Si el contenedor
 * tira una excepción antes de eso, el mensaje volverá a la cola para reintentos.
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
        if (messageId == null || messageId.isBlank()) {
            throw new IllegalArgumentException("messageId no puede ser null o vacío");
        }

        String idempotencyKey = IdempotencyKeyGenerator.of(messageId);

        log.debug("Intentando procesar mensaje idempotente: messageId={}, key={}",
                messageId, idempotencyKey);

        boolean acquired = store.tryAcquire(idempotencyKey, DEFAULT_TTL);
        if (!acquired) {
            log.warn("Mensaje ya fue procesado o está siendo procesado, ignorando: messageId={}", messageId);
        }
        return acquired;
    }

    /**
     * Marca el procesamiento como completado (evita reprocesar aunque no haya expirado el TTL).
     * Llamar SOLO después de que el procesamiento fue exitoso (sin lanzar excepciones).
     *
     * @param messageId el ID único del mensaje de Pub/Sub
     * @param store el almacén de idempotencia
     */
    public static void markCompleted(String messageId, IdempotencyStore store) {
        if (messageId == null || messageId.isBlank()) {
            throw new IllegalArgumentException("messageId no puede ser null o vacío");
        }

        String idempotencyKey = IdempotencyKeyGenerator.of(messageId);

        store.markCompleted(idempotencyKey);
        log.debug("Procesamiento completado: messageId={}, key={}",
                messageId, idempotencyKey);
    }
}
