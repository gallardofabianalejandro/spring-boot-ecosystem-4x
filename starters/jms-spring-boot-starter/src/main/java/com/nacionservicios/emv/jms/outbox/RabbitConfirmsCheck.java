package com.nacionservicios.emv.jms.outbox;

import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

/**
 * Falla al arrancar si el template no puede detectar un mensaje sin ruta: sin confirms correlados, returns y mandatory
 * el sink marcaria como enviado un mensaje que el broker descarto.
 */
public final class RabbitConfirmsCheck {

    private RabbitConfirmsCheck() {
    }

    public static void verify(RabbitTemplate template) {
        if (template.getConnectionFactory() instanceof CachingConnectionFactory factory) {
            if (!factory.isPublisherConfirms()) {
                throw misconfigured("spring.rabbitmq.publisher-confirm-type=correlated");
            }
            if (!factory.isPublisherReturns()) {
                throw misconfigured("spring.rabbitmq.publisher-returns=true");
            }
        }
        if (!Boolean.TRUE.equals(template.isMandatoryFor(new Message(new byte[0], new MessageProperties())))) {
            throw misconfigured("spring.rabbitmq.template.mandatory=true");
        }
    }

    private static IllegalStateException misconfigured(String property) {
        return new IllegalStateException("El outbox de RabbitMQ con wait-for-confirms necesita " + property
                + " para no marcar como enviado un mensaje sin ruta");
    }
}
