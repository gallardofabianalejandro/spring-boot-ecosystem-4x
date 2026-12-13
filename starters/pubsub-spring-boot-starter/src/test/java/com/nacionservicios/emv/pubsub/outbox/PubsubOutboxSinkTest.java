package com.nacionservicios.emv.pubsub.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.cloud.spring.pubsub.core.publisher.PubSubPublisherOperations;
import com.google.pubsub.v1.PubsubMessage;
import com.nacionservicios.emv.outbox.OutboxMessage;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class PubsubOutboxSinkTest {

    @Test
    void send_whenMessage_thenPublishesToTopicWithCloudEventAttributes() throws Exception {
        var publisher = mock(PubSubPublisherOperations.class);
        when(publisher.publish(eq("orders-placed"), any(PubsubMessage.class))).thenReturn(CompletableFuture.completedFuture("m1"));
        var sink = new PubsubOutboxSink(publisher, "/orders", Duration.ofSeconds(1));
        var message = new OutboxMessage(UUID.randomUUID(), "orders-placed", "order-7", "com.eshop.order.placed.v1",
                "{\"orderId\":7}", Map.of("tenant", "swn"), "00-t-s-01");

        sink.send(message);

        var captor = ArgumentCaptor.forClass(PubsubMessage.class);
        verify(publisher).publish(eq("orders-placed"), captor.capture());
        var sent = captor.getValue();
        assertThat(sent.getData().toStringUtf8()).isEqualTo("{\"orderId\":7}");
        assertThat(sent.getAttributesMap()).containsEntry("ce_id", message.id().toString())
                .containsEntry("ce_type", "com.eshop.order.placed.v1")
                .containsEntry("ce_key", "order-7")
                .containsEntry("traceparent", "00-t-s-01")
                .containsEntry("tenant", "swn");
    }

    @Test
    void send_whenPublishFails_thenThrowsSoRelayRetries() {
        var publisher = mock(PubSubPublisherOperations.class);
        when(publisher.publish(any(String.class), any(PubsubMessage.class)))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("pubsub caido")));
        var sink = new PubsubOutboxSink(publisher, "/orders", Duration.ofSeconds(1));

        assertThatThrownBy(() -> sink.send(OutboxMessage.of("t", "k", "x", "{}"))).hasRootCauseInstanceOf(IllegalStateException.class);
    }
}
