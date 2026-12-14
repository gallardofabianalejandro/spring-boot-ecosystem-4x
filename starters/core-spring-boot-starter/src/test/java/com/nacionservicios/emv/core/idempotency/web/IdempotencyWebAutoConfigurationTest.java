package com.nacionservicios.emv.core.idempotency.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.nacionservicios.emv.core.autoconfigure.CoreAutoConfiguration;
import com.nacionservicios.emv.core.autoconfigure.IdempotencyWebAutoConfiguration;
import com.nacionservicios.emv.core.autoconfigure.IdempotencyWebProperties;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;

class IdempotencyWebAutoConfigurationTest {

    private final WebApplicationContextRunner web = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(CoreAutoConfiguration.class, IdempotencyWebAutoConfiguration.class));

    @Test
    void aspect_whenWebAppWithExecutor_thenRegisteredWithDefaultHeader() {
        web.run(context -> {
            assertThat(context).hasSingleBean(IdempotentAspect.class);
            assertThat(context.getBean(IdempotencyWebProperties.class).header()).isEqualTo("Idempotency-Key");
        });
    }

    @Test
    void aspect_whenHeaderConfigured_thenPropertyIsBound() {
        web.withPropertyValues("app.infra.idempotency.web.header=X-Request-Id").run(context ->
                assertThat(context.getBean(IdempotencyWebProperties.class).header()).isEqualTo("X-Request-Id"));
    }

    @Test
    void aspect_whenWebDisabled_thenAbsent() {
        web.withPropertyValues("app.infra.idempotency.web.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(IdempotentAspect.class));
    }

    @Test
    void aspect_whenNoExecutor_thenAbsent() {
        web.withPropertyValues("app.infra.core.idempotency.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(IdempotentAspect.class));
    }

    @Test
    void aspect_whenNotWebApplication_thenAbsent() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(CoreAutoConfiguration.class, IdempotencyWebAutoConfiguration.class))
                .run(context -> assertThat(context).doesNotHaveBean(IdempotentAspect.class));
    }

    @Test
    void aspect_whenUserDefinesOne_thenBacksOff() {
        web.withBean("custom", IdempotentAspect.class, () -> new IdempotentAspect(null, null, "H"))
                .run(context -> assertThat(context).hasSingleBean(IdempotentAspect.class));
    }
}
