package com.nacionservicios.emv.kafka.outbox;

import static org.assertj.core.api.Assertions.assertThat;

import com.nacionservicios.emv.kafka.autoconfigure.KafkaAutoConfiguration;
import com.nacionservicios.emv.outbox.OutboxSink;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import java.util.Map;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.mockito.Mockito;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class KafkaOutboxSinkConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(KafkaAutoConfiguration.class))
            .withBean(ProducerFactory.class, () -> {
                var factory = Mockito.mock(ProducerFactory.class);
                Mockito.when(factory.getConfigurationProperties())
                        .thenReturn(Map.of(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, "localhost:1"));
                return factory;
            });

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
