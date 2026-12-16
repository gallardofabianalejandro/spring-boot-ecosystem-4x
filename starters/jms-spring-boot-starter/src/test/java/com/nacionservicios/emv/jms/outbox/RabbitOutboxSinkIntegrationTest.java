package com.nacionservicios.emv.jms.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nacionservicios.emv.outbox.OutboxMessage;
import java.time.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import org.testcontainers.utility.DockerImageName;

/** El sink contra un RabbitMQ real: el exchange sin binding da ack, pero el mensaje no puede figurar como enviado. */
@Testcontainers
class RabbitOutboxSinkIntegrationTest {

    @Container
    static final RabbitMQContainer RABBIT = new RabbitMQContainer(DockerImageName.parse("rabbitmq:4-management-alpine"));

    private static CachingConnectionFactory factory;
    private static RabbitTemplate template;
    private static RabbitAdmin admin;

    @BeforeAll
    static void connect() {
        factory = new CachingConnectionFactory(RABBIT.getHost(), RABBIT.getAmqpPort());
        factory.setUsername(RABBIT.getAdminUsername());
        factory.setPassword(RABBIT.getAdminPassword());
        factory.setPublisherConfirmType(CachingConnectionFactory.ConfirmType.CORRELATED);
        factory.setPublisherReturns(true);
        template = new RabbitTemplate(factory);
        template.setMandatory(true);
        admin = new RabbitAdmin(factory);
    }

    @AfterAll
    static void close() {
        factory.destroy();
    }

    @Test
    void send_whenExchangeHasNoBinding_thenFailsInsteadOfReportingSent() {
        admin.declareExchange(new DirectExchange("orders.nobinding"));
        var sink = new RabbitOutboxSink(template, "/orders", true, Duration.ofSeconds(10));

        assertThatThrownBy(() -> sink.send(OutboxMessage.of("orders.nobinding", "k", "x", "{}")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("sin ruta");
    }

    @Test
    void send_whenExchangeHasBinding_thenRoutesToTheQueue() throws Exception {
        var exchange = new DirectExchange("orders.bound");
        var queue = new Queue("orders.bound.q", true);
        admin.declareExchange(exchange);
        admin.declareQueue(queue);
        admin.declareBinding(BindingBuilder.bind(queue).to(exchange).with("k"));
        var sink = new RabbitOutboxSink(template, "/orders", true, Duration.ofSeconds(10));

        assertThatCode(() -> sink.send(OutboxMessage.of("orders.bound", "k", "x", "{\"a\":1}"))).doesNotThrowAnyException();

        assertThat(admin.getQueueInfo("orders.bound.q").getMessageCount()).isEqualTo(1);
    }

    @Test
    void verify_whenTemplateIsConfiguredAsInTheIntegrationSetup_thenPasses() {
        assertThatCode(() -> RabbitConfirmsCheck.verify(template)).doesNotThrowAnyException();
    }
}
