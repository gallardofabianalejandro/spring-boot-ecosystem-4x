package com.nacionservicios.emv.jms.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.nacionservicios.emv.outbox.OutboxMessage;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

class RabbitOutboxSinkTest {

    @Test
    void send_whenNoConfirms_thenPublishesToExchangeWithRoutingKeyAndCloudEventHeaders() {
        var template = mock(RabbitTemplate.class);
        var sink = new RabbitOutboxSink(template, "/orders", false, Duration.ofSeconds(1));
        var message = new OutboxMessage(UUID.randomUUID(), "orders", "order-7", "com.eshop.order.placed.v1",
                "{\"orderId\":7}", Map.of("tenant", "swn"), "00-t-s-01");

        sink.send(message);

        var captor = ArgumentCaptor.forClass(Message.class);
        verify(template).send(eq("orders"), eq("order-7"), captor.capture());
        var sent = captor.getValue();
        assertThat(new String(sent.getBody())).isEqualTo("{\"orderId\":7}");
        var headers = sent.getMessageProperties().getHeaders();
        assertThat(headers).containsEntry("ce_id", message.id().toString())
                .containsEntry("ce_type", "com.eshop.order.placed.v1")
                .containsEntry("ce_specversion", "1.0")
                .containsEntry("ce_source", "/orders")
                .containsEntry("traceparent", "00-t-s-01")
                .containsEntry("tenant", "swn");
        assertThat(sent.getMessageProperties().getMessageId()).isEqualTo(message.id().toString());
    }

    @Test
    void send_whenConfirmsEnabled_thenGoesThroughInvokeToWaitForTheBroker() {
        var template = mock(RabbitTemplate.class);
        var sink = new RabbitOutboxSink(template, "/orders", true, Duration.ofSeconds(1));

        sink.send(OutboxMessage.of("orders", null, "x", "{}"));

        verify(template).invoke(any());
    }
}
