package com.nacionservicios.emv.pubsub.autoconfigure;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class PubsubAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(PubsubAutoConfiguration.class));

    @Test
    void whenPubsubStarter_thenRegistersProperties() {
        contextRunner.run(context -> {
            assertThat(context)
                    .hasSingleBean(PubsubPlatformProperties.class);
            PubsubPlatformProperties props = context.getBean(PubsubPlatformProperties.class);
            assertThat(props.enabled()).isTrue();
            assertThat(props.ackDeadline()).isEqualTo(Duration.ofSeconds(10));
        });
    }

    @Test
    void whenDisabledByProperty_thenNoProperties() {
        contextRunner
                .withPropertyValues("app.infra.pubsub.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(PubsubPlatformProperties.class));
    }

    @Test
    void whenCustomAckDeadline_thenUsesThat() {
        contextRunner
                .withPropertyValues("app.infra.pubsub.ack-deadline=PT30S")
                .run(context -> {
                    PubsubPlatformProperties props = context.getBean(PubsubPlatformProperties.class);
                    assertThat(props.ackDeadline()).isEqualTo(Duration.ofSeconds(30));
                });
    }
}
