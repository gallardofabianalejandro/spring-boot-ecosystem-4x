package com.nacionservicios.emv.jms.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.core.annotation.MergedAnnotations;

class RabbitAutoConfigurationOrderTest {

    @Test
    void autoConfiguration_whenOutboxIsPresent_thenDeclaresItRunsBeforeOutbox() {
        var annotation = MergedAnnotations.from(RabbitAutoConfiguration.class).get(AutoConfiguration.class);

        assertThat(annotation.getStringArray("beforeName"))
                .contains("com.nacionservicios.emv.outbox.OutboxAutoConfiguration");
    }

    @Test
    void autoConfiguration_whenSpringBootProvidesTheTemplate_thenRunsAfterItsAutoConfiguration() {
        var annotation = MergedAnnotations.from(RabbitAutoConfiguration.class).get(AutoConfiguration.class);

        assertThat(annotation.getStringArray("afterName"))
                .contains("org.springframework.boot.rabbitmq.autoconfigure.RabbitAutoConfiguration");
    }
}
