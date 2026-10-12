package com.nacionservicios.emv.pubsub.autoconfigure;

import com.google.cloud.spring.pubsub.core.PubSubTemplate;
import com.nacionservicios.emv.pubsub.deadletter.PubsubDeadLetterPublisher;
import com.nacionservicios.emv.pubsub.support.IdempotentPubsubAckSupport;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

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
            assertThat(props.deadLetter().enabled()).isTrue();
            assertThat(props.deadLetter().suffix()).isEqualTo("-dlq");
            assertThat(props.deadLetter().maxDeliveryAttempts()).isEqualTo(5);
            assertThat(props.deadLetter().topic()).isNull();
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

    @Test
    void whenCustomDeadLetterProperties_thenBindsNestedGroup() {
        contextRunner
                .withPropertyValues(
                        "app.infra.pubsub.dead-letter.suffix=.dead",
                        "app.infra.pubsub.dead-letter.max-delivery-attempts=8",
                        "app.infra.pubsub.dead-letter.topic=descartes")
                .run(context -> {
                    PubsubPlatformProperties props = context.getBean(PubsubPlatformProperties.class);
                    assertThat(props.deadLetter().suffix()).isEqualTo(".dead");
                    assertThat(props.deadLetter().maxDeliveryAttempts()).isEqualTo(8);
                    assertThat(props.deadLetter().topic()).isEqualTo("descartes");
                });
    }

    @Test
    void idempotentPubsubAckSupport_whenEnabled_thenRegistersDefaultBean() {
        contextRunner.run(context -> assertThat(context).hasSingleBean(IdempotentPubsubAckSupport.class));
    }

    @Test
    void idempotentPubsubAckSupport_whenDisabledByProperty_thenNoBean() {
        contextRunner
                .withPropertyValues("app.infra.pubsub.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(IdempotentPubsubAckSupport.class));
    }

    @Test
    void idempotentPubsubAckSupport_whenUserBeanPresent_thenBacksOff() {
        contextRunner
                .withUserConfiguration(CustomSupportConfig.class)
                .run(context -> assertThat(context.getBean(IdempotentPubsubAckSupport.class))
                        .isInstanceOf(CustomSupportConfig.MarkerIdempotentPubsubAckSupport.class));
    }

    @Test
    void pubsubDeadLetterPublisher_whenNoPubSubTemplate_thenNoBean() {
        contextRunner.run(context -> assertThat(context).doesNotHaveBean(PubsubDeadLetterPublisher.class));
    }

    @Test
    void pubsubDeadLetterPublisher_whenPubSubTemplatePresent_thenRegistersBean() {
        contextRunner
                .withUserConfiguration(PubSubTemplateConfig.class)
                .run(context -> assertThat(context).hasSingleBean(PubsubDeadLetterPublisher.class));
    }

    @Test
    void pubsubDeadLetterPublisher_whenDisabledByProperty_thenNoBean() {
        contextRunner
                .withUserConfiguration(PubSubTemplateConfig.class)
                .withPropertyValues("app.infra.pubsub.dead-letter.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(PubsubDeadLetterPublisher.class));
    }

    @Configuration
    static class CustomSupportConfig {
        @Bean
        IdempotentPubsubAckSupport idempotentPubsubAckSupport() {
            return new MarkerIdempotentPubsubAckSupport();
        }

        /** Solo para distinguir en el test que ganó el bean del usuario, no el default. */
        static class MarkerIdempotentPubsubAckSupport extends IdempotentPubsubAckSupport {
        }
    }

    @Configuration
    static class PubSubTemplateConfig {
        @Bean
        PubSubTemplate pubSubTemplate() {
            return mock(PubSubTemplate.class);
        }
    }
}
