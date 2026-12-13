package com.nacionservicios.emv.kafka.outbox;

import com.nacionservicios.emv.outbox.OutboxMessage;
import com.nacionservicios.emv.outbox.OutboxSink;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.producer.Producer;
import org.apache.kafka.clients.producer.ProducerRecord;

/**
 * Publica el mensaje del outbox como CloudEvents 1.0 en modo binario: el payload JSON va en el valor y los atributos
 * en cabeceras {@code ce_*}. El eventId ({@code ce_id}) es el id del outbox, estable entre reintentos, para que el
 * consumidor deduplique los reenvios.
 */
public class KafkaOutboxSink implements OutboxSink {

    private final Producer<String, String> producer;
    private final String source;
    private final Duration sendTimeout;

    public KafkaOutboxSink(Producer<String, String> producer, String source, Duration sendTimeout) {
        this.producer = producer;
        this.source = source;
        this.sendTimeout = sendTimeout;
    }

    @Override
    public void send(OutboxMessage message) throws Exception {
        var record = new ProducerRecord<String, String>(message.destination(), message.key(), message.payload());
        message.headers().forEach((k, v) -> add(record, k, v));
        add(record, "ce_specversion", "1.0");
        add(record, "ce_id", message.id().toString());
        add(record, "ce_type", message.type());
        add(record, "ce_source", source);
        add(record, "content-type", "application/json");
        if (message.traceparent() != null) {
            add(record, "traceparent", message.traceparent());
        }
        producer.send(record).get(sendTimeout.toMillis(), TimeUnit.MILLISECONDS);
    }

    private static void add(ProducerRecord<String, String> record, String name, String value) {
        record.headers().remove(name);
        record.headers().add(name, value.getBytes(StandardCharsets.UTF_8));
    }
}
