package com.nacionservicios.emv.testing.messaging;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;

/** Ayudas para probar mensajeria con un Kafka real (Testcontainers): leer un topic hasta ver N mensajes. */
public final class KafkaTestSupport {

    private KafkaTestSupport() {
    }

    /** Consumidor de Strings con grupo propio, desde el principio del topic. Cerrarlo al terminar. */
    public static KafkaConsumer<String, String> consumerFor(String bootstrapServers, String... topics) {
        var consumer = new KafkaConsumer<String, String>(Map.<String, Object>of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers,
                ConsumerConfig.GROUP_ID_CONFIG, "test-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class));
        consumer.subscribe(List.of(topics));
        return consumer;
    }

    /** Sondea hasta juntar {@code expected} mensajes; si vence el plazo falla con lo que alcanzo a ver. */
    public static List<ConsumerRecord<String, String>> awaitRecords(Consumer<String, String> consumer, int expected,
            Duration timeout) {
        var seen = new ArrayList<ConsumerRecord<String, String>>();
        long deadline = System.nanoTime() + timeout.toNanos();
        while (seen.size() < expected && System.nanoTime() < deadline) {
            consumer.poll(Duration.ofMillis(200)).forEach(seen::add);
        }
        if (seen.size() < expected) {
            throw new AssertionError("Se esperaban " + expected + " mensajes y llegaron " + seen.size()
                    + " (" + seen.size() + " de " + expected + ") en " + timeout);
        }
        return seen;
    }

    /** Valor de una cabecera como texto, o null si no esta. */
    public static String header(ConsumerRecord<?, ?> record, String name) {
        var header = record.headers().lastHeader(name);
        return header == null ? null : new String(header.value(), StandardCharsets.UTF_8);
    }
}
