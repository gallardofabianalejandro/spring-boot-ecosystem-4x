package com.nacionservicios.emv.pubsub.deadletter;

import com.google.cloud.pubsub.v1.Subscriber;
import com.google.cloud.spring.pubsub.core.publisher.PubSubPublisherOperations;
import com.google.cloud.spring.pubsub.support.BasicAcknowledgeablePubsubMessage;
import com.google.pubsub.v1.PubsubMessage;
import com.nacionservicios.emv.pubsub.autoconfigure.PubsubPlatformProperties;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * Dead-letter del lado de la aplicación: re-publica un mensaje veneno en un
 * tópico de descarte y deja trazas del fallo en los atributos. Es el equivalente
 * funcional del {@code DeadLetterPublishingRecoverer} de spring-kafka — que
 * tampoco usa una feature del broker, sino que republica desde el cliente.
 *
 * Para el {@code deadLetterPolicy} nativo de la subscription (contador de
 * entregas del broker + reenvío automático) ver el README: es configuración de
 * infraestructura, el starter no la crea.
 */
public class PubsubDeadLetterPublisher {

    public static final String ATTR_ORIGINAL_MESSAGE_ID = "x-dead-letter-original-message-id";
    public static final String ATTR_ORIGINAL_SOURCE = "x-dead-letter-original-source";
    public static final String ATTR_DELIVERY_ATTEMPT = "x-dead-letter-delivery-attempt";
    public static final String ATTR_EXCEPTION_CLASS = "x-dead-letter-exception";
    public static final String ATTR_EXCEPTION_MESSAGE = "x-dead-letter-exception-message";

    /** Pub/Sub rechaza atributos cuya clave empieza con este prefijo: se filtran al copiar. */
    private static final String RESERVED_ATTRIBUTE_PREFIX = "goog";

    private final PubSubPublisherOperations publisher;
    private final PubsubPlatformProperties.DeadLetter config;

    public PubsubDeadLetterPublisher(PubSubPublisherOperations publisher, PubsubPlatformProperties.DeadLetter config) {
        this.publisher = publisher;
        this.config = config;
    }

    /**
     * Tópico de descarte: el configurado explícitamente en
     * {@code app.infra.pubsub.dead-letter.topic}, o {@code <source><suffix>}.
     */
    public String deadLetterTopicFor(String source) {
        if (config.topic() != null && !config.topic().isBlank()) {
            return config.topic();
        }
        if (source == null || source.isBlank()) {
            throw new IllegalArgumentException("source no puede ser null o vacío sin dead-letter.topic configurado");
        }
        return source + config.suffix();
    }

    /**
     * Número de entrega del broker. Solo viene poblado si la subscription tiene
     * {@code deadLetterPolicy} nativo — sin política, Pub/Sub no lleva contador y
     * esto devuelve {@code Optional.empty()}.
     */
    public Optional<Integer> deliveryAttempt(PubsubMessage message) {
        return Optional.ofNullable(Subscriber.getDeliveryAttempt(message));
    }

    /**
     * {@code true} si el broker ya entregó el mensaje al menos
     * {@code maxDeliveryAttempts} veces. Devuelve {@code false} cuando no hay
     * contador disponible: en ese caso la decisión de descartar es del listener.
     */
    public boolean exhausted(PubsubMessage message) {
        return deliveryAttempt(message)
                .filter(attempt -> attempt >= config.maxDeliveryAttempts())
                .isPresent();
    }

    /** Re-publica usando la subscription de origen para derivar el tópico de descarte. */
    public CompletableFuture<String> publish(BasicAcknowledgeablePubsubMessage message, Throwable cause) {
        String source = message.getProjectSubscriptionName().getSubscription();
        return publish(source, message.getPubsubMessage(), cause);
    }

    /**
     * Re-publica el payload original en el tópico de descarte. No se propaga la
     * ordering key: el tópico de dead-letter no tiene por qué tener message
     * ordering habilitado y el publish fallaría.
     */
    public CompletableFuture<String> publish(String source, PubsubMessage message, Throwable cause) {
        PubsubMessage payload = PubsubMessage.newBuilder()
                .setData(message.getData())
                .putAllAttributes(copyableAttributes(message))
                .putAllAttributes(diagnostics(source, message, cause))
                .build();
        return publisher.publish(deadLetterTopicFor(source), payload);
    }

    private Map<String, String> copyableAttributes(PubsubMessage message) {
        Map<String, String> copy = new LinkedHashMap<>();
        message.getAttributesMap().forEach((key, value) -> {
            if (!key.toLowerCase(Locale.ROOT).startsWith(RESERVED_ATTRIBUTE_PREFIX)) {
                copy.put(key, value);
            }
        });
        return copy;
    }

    private Map<String, String> diagnostics(String source, PubsubMessage message, Throwable cause) {
        Map<String, String> attributes = new LinkedHashMap<>();
        if (source != null && !source.isBlank()) {
            attributes.put(ATTR_ORIGINAL_SOURCE, source);
        }
        if (!message.getMessageId().isBlank()) {
            attributes.put(ATTR_ORIGINAL_MESSAGE_ID, message.getMessageId());
        }
        deliveryAttempt(message).ifPresent(attempt -> attributes.put(ATTR_DELIVERY_ATTEMPT, String.valueOf(attempt)));
        if (cause != null) {
            attributes.put(ATTR_EXCEPTION_CLASS, cause.getClass().getName());
            if (cause.getMessage() != null) {
                attributes.put(ATTR_EXCEPTION_MESSAGE, cause.getMessage());
            }
        }
        return attributes;
    }
}
