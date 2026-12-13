package com.nacionservicios.emv.kafka.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nacionservicios.emv.outbox.OutboxMessage;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.apache.kafka.clients.producer.MockProducer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.Test;

class KafkaOutboxSinkTest {

    private String header(org.apache.kafka.clients.producer.ProducerRecord<String, String> r, String name) {
        return new String(r.headers().lastHeader(name).value(), StandardCharsets.UTF_8);
    }

    @Test
    void send_whenMessage_thenPublishesKeyPayloadAndCloudEventHeaders() throws Exception {
        var producer = new MockProducer<>(true, null, new StringSerializer(), new StringSerializer());
        var sink = new KafkaOutboxSink(producer, "/orders", Duration.ofSeconds(1));
        var message = new OutboxMessage(java.util.UUID.randomUUID(), "orders.placed.v1", "order-7",
                "com.eshop.order.placed.v1", "{\"orderId\":7}", java.util.Map.of("tenant", "swn"), "00-t-s-01");

        sink.send(message);

        var sent = producer.history().getFirst();
        assertThat(sent.topic()).isEqualTo("orders.placed.v1");
        assertThat(sent.key()).isEqualTo("order-7");
        assertThat(sent.value()).isEqualTo("{\"orderId\":7}");
        assertThat(header(sent, "ce_specversion")).isEqualTo("1.0");
        assertThat(header(sent, "ce_id")).isEqualTo(message.id().toString());
        assertThat(header(sent, "ce_type")).isEqualTo("com.eshop.order.placed.v1");
        assertThat(header(sent, "ce_source")).isEqualTo("/orders");
        assertThat(header(sent, "traceparent")).isEqualTo("00-t-s-01");
        assertThat(header(sent, "tenant")).isEqualTo("swn");
    }

    @Test
    void send_whenBrokerFails_thenThrowsSoRelayRetries() {
        var producer = new MockProducer<>(false, null, new StringSerializer(), new StringSerializer());
        var sink = new KafkaOutboxSink(producer, "/orders", Duration.ofSeconds(1));
        var failing = new Thread(() -> {
            while (producer.history().isEmpty()) {
                Thread.onSpinWait();
            }
            producer.errorNext(new IllegalStateException("broker caido"));
        });
        failing.start();

        assertThatThrownBy(() -> sink.send(OutboxMessage.of("t", "k", "x", "{}")))
                .hasRootCauseInstanceOf(IllegalStateException.class);
    }
}
