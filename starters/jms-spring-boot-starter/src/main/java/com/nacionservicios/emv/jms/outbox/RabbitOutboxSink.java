package com.nacionservicios.emv.jms.outbox;

import com.nacionservicios.emv.outbox.OutboxMessage;
import com.nacionservicios.emv.outbox.OutboxSink;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

/**
 * Publica el outbox en un exchange de RabbitMQ: {@code destination} es el exchange y {@code key} la routing key.
 * Atributos CloudEvents en cabeceras {@code ce_*}. Con {@code waitForConfirms} espera el confirm del broker (requiere
 * {@code spring.rabbitmq.publisher-confirm-type=simple}); sin confirm no hay garantia de entrega.
 */
public class RabbitOutboxSink implements OutboxSink {

    private final RabbitTemplate template;
    private final String source;
    private final boolean waitForConfirms;
    private final Duration confirmTimeout;

    public RabbitOutboxSink(RabbitTemplate template, String source, boolean waitForConfirms, Duration confirmTimeout) {
        this.template = template;
        this.source = source;
        this.waitForConfirms = waitForConfirms;
        this.confirmTimeout = confirmTimeout;
    }

    @Override
    public void send(OutboxMessage message) {
        var props = new MessageProperties();
        props.setMessageId(message.id().toString());
        props.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        props.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
        message.headers().forEach(props::setHeader);
        props.setHeader("ce_specversion", "1.0");
        props.setHeader("ce_id", message.id().toString());
        props.setHeader("ce_type", message.type());
        props.setHeader("ce_source", source);
        if (message.traceparent() != null) {
            props.setHeader("traceparent", message.traceparent());
        }
        var amqp = new Message(message.payload().getBytes(StandardCharsets.UTF_8), props);
        var routingKey = message.key() == null ? "" : message.key();
        if (waitForConfirms) {
            template.invoke(ops -> {
                ops.send(message.destination(), routingKey, amqp);
                ops.waitForConfirmsOrDie(confirmTimeout.toMillis());
                return null;
            });
        } else {
            template.send(message.destination(), routingKey, amqp);
        }
    }
}
