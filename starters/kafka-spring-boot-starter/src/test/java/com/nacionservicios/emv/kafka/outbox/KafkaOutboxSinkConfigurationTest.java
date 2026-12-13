package com.nacionservicios.emv.kafka.outbox;

import static org.assertj.core.api.Assertions.assertThat;

import com.nacionservicios.emv.kafka.autoconfigure.KafkaAutoConfiguration;
import com.nacionservicios.emv.outbox.OutboxSink;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class KafkaOutboxSinkConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(KafkaAutoConfiguration.class))
            .withBean(KafkaProperties.class, KafkaProperties::new)
            .withPropertyValues("spring.kafka.bootstrap-servers=localhost:1");

    @Test
    void context_whenOutboxNotEnabled_thenNoSink() {
        runner.run(ctx -> assertThat(ctx).doesNotHaveBean(OutboxSink.class));
    }

    @Test
    void context_whenOutboxEnabled_thenKafkaSinkIsRegistered() {
        runner.withPropertyValues("app.infra.kafka.outbox.enabled=true")
                .run(ctx -> assertThat(ctx.getBean(OutboxSink.class)).isInstanceOf(KafkaOutboxSink.class));
    }
}
