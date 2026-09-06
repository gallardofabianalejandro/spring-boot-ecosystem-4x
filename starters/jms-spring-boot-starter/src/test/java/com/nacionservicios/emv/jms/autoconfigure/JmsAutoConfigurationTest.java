package com.nacionservicios.emv.jms.autoconfigure;

import com.nacionservicios.emv.jms.idempotency.IdempotentJmsMessageSupport;
import com.nacionservicios.emv.jms.idempotency.IdempotentRabbitMessageSupport;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

class JmsAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(IbmMqAutoConfiguration.class, RabbitAutoConfiguration.class));

    @Test
    void ibmMqAutoConfiguration_whenDisabledByDefault_thenNoBean() {
        contextRunner.run(context -> assertThat(context)
                .doesNotHaveBean(IdempotentJmsMessageSupport.class));
    }

    @Test
    void ibmMqAutoConfiguration_whenEnabledByProperty_thenRegistersBean() {
        contextRunner
                .withPropertyValues("app.infra.jms.ibm-mq.enabled=true")
                .run(context -> assertThat(context)
                        .hasSingleBean(IdempotentJmsMessageSupport.class));
    }

    @Test
    void idempotentJmsMessageSupport_whenUserBeanPresent_thenBacksOff() {
        contextRunner
                .withPropertyValues("app.infra.jms.ibm-mq.enabled=true")
                .withUserConfiguration(CustomJmsConfig.class)
                .run(context -> assertThat(context.getBean(IdempotentJmsMessageSupport.class))
                        .isInstanceOf(CustomJmsConfig.MarkerIdempotentJmsMessageSupport.class));
    }

    @Test
    void rabbitAutoConfiguration_whenDisabledByDefault_thenNoBean() {
        contextRunner.run(context -> assertThat(context)
                .doesNotHaveBean(IdempotentRabbitMessageSupport.class));
    }

    @Test
    void rabbitAutoConfiguration_whenEnabledByProperty_thenRegistersBean() {
        contextRunner
                .withPropertyValues("app.infra.jms.rabbit.enabled=true")
                .withUserConfiguration(RabbitTemplateConfig.class)
                .run(context -> assertThat(context)
                        .hasSingleBean(IdempotentRabbitMessageSupport.class));
    }

    @Test
    void idempotentRabbitMessageSupport_whenUserBeanPresent_thenBacksOff() {
        contextRunner
                .withPropertyValues("app.infra.jms.rabbit.enabled=true")
                .withUserConfiguration(CustomRabbitConfig.class)
                .run(context -> assertThat(context.getBean(IdempotentRabbitMessageSupport.class))
                        .isInstanceOf(CustomRabbitConfig.MarkerIdempotentRabbitMessageSupport.class));
    }

    @Configuration
    static class CustomJmsConfig {
        @Bean
        IdempotentJmsMessageSupport idempotentJmsMessageSupport() {
            return new MarkerIdempotentJmsMessageSupport();
        }

        /** Solo para distinguir en el test que gano el bean del usuario, no el default. */
        static class MarkerIdempotentJmsMessageSupport extends IdempotentJmsMessageSupport {
        }
    }

    @Configuration
    static class RabbitTemplateConfig {
        @Bean
        RabbitTemplate rabbitTemplate() {
            return Mockito.mock(RabbitTemplate.class);
        }
    }

    @Configuration
    static class CustomRabbitConfig {
        @Bean
        RabbitTemplate rabbitTemplate() {
            return Mockito.mock(RabbitTemplate.class);
        }

        @Bean
        IdempotentRabbitMessageSupport idempotentRabbitMessageSupport() {
            return new MarkerIdempotentRabbitMessageSupport();
        }

        /** Solo para distinguir en el test que gano el bean del usuario, no el default. */
        static class MarkerIdempotentRabbitMessageSupport extends IdempotentRabbitMessageSupport {
        }
    }
}
