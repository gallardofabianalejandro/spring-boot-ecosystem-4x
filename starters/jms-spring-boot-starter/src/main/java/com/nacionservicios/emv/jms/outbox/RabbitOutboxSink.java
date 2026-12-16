package com.nacionservicios.emv.jms.outbox;

import com.nacionservicios.emv.outbox.CloudEvents;
import com.nacionservicios.emv.outbox.OutboxMessage;
import com.nacionservicios.emv.outbox.OutboxSink;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

/**
 * Publica el outbox en un exchange de RabbitMQ: {@code destination} es el exchange y {@code key} la routing key.
 * Atributos CloudEvents en cabeceras {@code ce_*}. Con {@code waitForConfirms} el envio solo termina bien si el broker
 * confirma (ack) y no devuelve el mensaje por falta de ruta: un exchange sin binding da ack igual, asi que hacen falta
 * {@code spring.rabbitmq.publisher-confirm-type=correlated}, {@code publisher-returns=true} y
 * {@code spring.rabbitmq.template.mandatory=true}. Sin confirm no hay garantia de entrega.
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
    public void send(OutboxMessage message) throws Exception {
        var props = new MessageProperties();
        props.setMessageId(message.id().toString());
        props.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        props.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
        CloudEvents.attributes(message, source).forEach(props::setHeader);
        var amqp = new Message(message.payload().getBytes(StandardCharsets.UTF_8), props);
        var routingKey = message.key() == null ? "" : message.key();
        if (!waitForConfirms) {
            template.send(message.destination(), routingKey, amqp);
            return;
        }
        var correlation = new CorrelationData(message.id().toString());
        template.send(message.destination(), routingKey, amqp, correlation);
        var confirm = correlation.getFuture().get(confirmTimeout.toMillis(), TimeUnit.MILLISECONDS);
        var returned = correlation.getReturned();
        if (returned != null) {
            throw new IllegalStateException("Mensaje " + message.id() + " sin ruta en el exchange '"
                    + returned.getExchange() + "' (" + returned.getReplyText() + ")");
        }
        if (!confirm.isAck()) {
            throw new IllegalStateException("Mensaje " + message.id() + " rechazado por el broker (nack): " + confirm.getReason());
        }
    }
}
