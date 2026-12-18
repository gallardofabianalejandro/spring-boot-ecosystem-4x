package com.nacionservicios.emv.jms.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import com.nacionservicios.emv.outbox.OutboxSink;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** Cableado real: con el RabbitTemplate que crea Spring Boot (no uno armado a mano) el sink del outbox tiene que existir. */
class RabbitOutboxSinkWiringTest {

    private static Class<?> bootRabbit() throws ClassNotFoundException {
        return Class.forName("org.springframework.boot.rabbitmq.autoconfigure.RabbitAutoConfiguration");
    }

    @Test
    void outboxSink_whenSpringBootCreatesTheRabbitTemplate_thenTheSinkIsRegistered() throws Exception {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(bootRabbit(), RabbitAutoConfiguration.class))
                .withPropertyValues("app.infra.jms.rabbit.enabled=true", "app.infra.jms.rabbit.outbox.enabled=true",
                        "spring.rabbitmq.publisher-confirm-type=correlated", "spring.rabbitmq.publisher-returns=true",
                        "spring.rabbitmq.template.mandatory=true")
                .run(ctx -> assertThat(ctx).hasSingleBean(OutboxSink.class));
    }
}
