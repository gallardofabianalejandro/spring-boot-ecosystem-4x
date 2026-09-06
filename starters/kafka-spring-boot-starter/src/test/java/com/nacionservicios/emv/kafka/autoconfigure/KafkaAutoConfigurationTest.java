package com.nacionservicios.emv.kafka.autoconfigure;

import com.nacionservicios.emv.kafka.idempotency.IdempotentKafkaListenerSupport;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class KafkaAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(KafkaAutoConfiguration.class));

    @Test
    void idempotentKafkaListenerSupport_whenEnabled_thenRegistersDefaultBean() {
        contextRunner.run(context -> assertThat(context).hasSingleBean(IdempotentKafkaListenerSupport.class));
    }

    @Test
    void idempotentKafkaListenerSupport_whenDisabledByProperty_thenNoBean() {
        contextRunner
                .withPropertyValues("app.infra.kafka.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(IdempotentKafkaListenerSupport.class));
    }

    @Test
    void idempotentKafkaListenerSupport_whenUserBeanPresent_thenBacksOff() {
        contextRunner
                .withUserConfiguration(CustomSupportConfig.class)
                .run(context -> assertThat(context.getBean(IdempotentKafkaListenerSupport.class))
                        .isInstanceOf(CustomSupportConfig.MarkerIdempotentKafkaListenerSupport.class));
    }

    @Test
    void deadLetterPublishingRecoverer_whenNoKafkaTemplate_thenNoBean() {
        contextRunner.run(context -> assertThat(context).doesNotHaveBean(DeadLetterPublishingRecoverer.class));
    }

    @Test
    void deadLetterPublishingRecoverer_whenKafkaTemplatePresent_thenRegistersBean() {
        contextRunner
                .withUserConfiguration(KafkaTemplateConfig.class)
                .run(context -> assertThat(context).hasSingleBean(DeadLetterPublishingRecoverer.class));
    }

    @Test
    void deadLetterPublishingRecoverer_whenDisabledByProperty_thenNoBean() {
        contextRunner
                .withUserConfiguration(KafkaTemplateConfig.class)
                .withPropertyValues("app.infra.kafka.dead-letter.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(DeadLetterPublishingRecoverer.class));
    }

    @Configuration
    static class CustomSupportConfig {
        @Bean
        IdempotentKafkaListenerSupport idempotentKafkaListenerSupport() {
            return new MarkerIdempotentKafkaListenerSupport();
        }

        /** Solo para distinguir en el test que gano el bean del usuario, no el default. */
        static class MarkerIdempotentKafkaListenerSupport extends IdempotentKafkaListenerSupport {
        }
    }

    @Configuration
    static class KafkaTemplateConfig {
        @Bean
        @SuppressWarnings("unchecked")
        KafkaTemplate<Object, Object> kafkaTemplate() {
            return mock(KafkaTemplate.class);
        }
    }
}
