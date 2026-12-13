package com.nacionservicios.emv.pubsub.outbox;

import com.google.cloud.spring.pubsub.core.publisher.PubSubPublisherOperations;
import com.google.protobuf.ByteString;
import com.google.pubsub.v1.PubsubMessage;
import com.nacionservicios.emv.outbox.OutboxMessage;
import com.nacionservicios.emv.outbox.OutboxSink;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * Publica el outbox en un topic de Pub/Sub ({@code destination}). Atributos CloudEvents como atributos del mensaje
 * ({@code ce_*}); la clave viaja en {@code ce_key} y no como ordering key, que exige ordering habilitado en el topic.
 */
public class PubsubOutboxSink implements OutboxSink {

    private final PubSubPublisherOperations publisher;
    private final String source;
    private final Duration sendTimeout;

    public PubsubOutboxSink(PubSubPublisherOperations publisher, String source, Duration sendTimeout) {
        this.publisher = publisher;
        this.source = source;
        this.sendTimeout = sendTimeout;
    }

    @Override
    public void send(OutboxMessage message) throws Exception {
        var builder = PubsubMessage.newBuilder()
                .setData(ByteString.copyFrom(message.payload(), StandardCharsets.UTF_8))
                .putAllAttributes(message.headers())
                .putAttributes("ce_specversion", "1.0")
                .putAttributes("ce_id", message.id().toString())
                .putAttributes("ce_type", message.type())
                .putAttributes("ce_source", source)
                .putAttributes("content-type", "application/json");
        if (message.key() != null) {
            builder.putAttributes("ce_key", message.key());
        }
        if (message.traceparent() != null) {
            builder.putAttributes("traceparent", message.traceparent());
        }
        publisher.publish(message.destination(), builder.build()).get(sendTimeout.toMillis(), TimeUnit.MILLISECONDS);
    }
}
