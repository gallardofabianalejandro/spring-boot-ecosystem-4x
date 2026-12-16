package com.nacionservicios.emv.jms.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.nacionservicios.emv.outbox.OutboxMessage;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.ReturnedMessage;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

class RabbitOutboxSinkTest {

    @Test
    void send_whenNoConfirms_thenPublishesToExchangeWithRoutingKeyAndCloudEventHeaders() throws Exception {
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
    void send_whenBrokerAcksAndNothingReturned_thenCompletes() {
        var template = mock(RabbitTemplate.class);
        answerWith(template, true, false);
        var sink = new RabbitOutboxSink(template, "/orders", true, Duration.ofSeconds(1));

        assertThatCode(() -> sink.send(OutboxMessage.of("orders", "k", "x", "{}"))).doesNotThrowAnyException();
    }

    @Test
    void send_whenMessageIsReturnedUnroutable_thenThrowsSoTheRelayKeepsItPending() {
        var template = mock(RabbitTemplate.class);
        answerWith(template, true, true);
        var sink = new RabbitOutboxSink(template, "/orders", true, Duration.ofSeconds(1));

        assertThatThrownBy(() -> sink.send(OutboxMessage.of("orders", "k", "x", "{}")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("NO_ROUTE");
    }

    @Test
    void send_whenBrokerNacks_thenThrows() {
        var template = mock(RabbitTemplate.class);
        answerWith(template, false, false);
        var sink = new RabbitOutboxSink(template, "/orders", true, Duration.ofSeconds(1));

        assertThatThrownBy(() -> sink.send(OutboxMessage.of("orders", "k", "x", "{}")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("nack");
    }

    @Test
    void send_whenNoConfirmArrivesInTime_thenThrowsTimeout() {
        var template = mock(RabbitTemplate.class);
        var sink = new RabbitOutboxSink(template, "/orders", true, Duration.ofMillis(50));

        assertThatThrownBy(() -> sink.send(OutboxMessage.of("orders", "k", "x", "{}")))
                .isInstanceOf(TimeoutException.class);
    }

    /** El broker contesta el envio: ack o nack, y opcionalmente devuelve el mensaje sin ruta antes del ack. */
    private static void answerWith(RabbitTemplate template, boolean ack, boolean returned) {
        doAnswer(inv -> {
            Message msg = inv.getArgument(2);
            CorrelationData correlation = inv.getArgument(3);
            if (returned) {
                correlation.setReturned(new ReturnedMessage(msg, 312, "NO_ROUTE", inv.getArgument(0), inv.getArgument(1)));
            }
            correlation.getFuture().complete(new CorrelationData.Confirm(ack, ack ? null : "nack"));
            return null;
        }).when(template).send(anyString(), anyString(), any(Message.class), any(CorrelationData.class));
    }
}
