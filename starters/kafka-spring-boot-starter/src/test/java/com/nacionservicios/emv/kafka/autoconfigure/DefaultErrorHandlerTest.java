package com.nacionservicios.emv.kafka.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DefaultErrorHandler;

class DefaultErrorHandlerTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(KafkaAutoConfiguration.class));

    @Test
    void context_whenNoErrorHandlerDefined_thenProvidesDefaultErrorHandlerWithBoundedRetries() {
        runner.run(ctx -> assertThat(ctx).hasSingleBean(DefaultErrorHandler.class));
    }

    @Test
    void context_whenServiceDefinesItsOwnErrorHandler_thenBacksOff() {
        runner.withBean(CommonErrorHandler.class, () -> new DefaultErrorHandler())
                .run(ctx -> assertThat(ctx).getBeans(CommonErrorHandler.class).hasSize(1));
    }
}
