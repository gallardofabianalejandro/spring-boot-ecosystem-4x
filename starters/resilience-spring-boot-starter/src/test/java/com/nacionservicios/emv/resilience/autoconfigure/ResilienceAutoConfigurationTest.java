package com.nacionservicios.emv.resilience.autoconfigure;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class ResilienceAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ResilienceAutoConfiguration.class));

    @Test
    void whenResilienceInClasspath_thenAutoConfigurationLoads() {
        contextRunner.run(context ->
                assertThat(context).hasSingleBean(ResiliencePlatformProperties.class));
    }

    @Test
    void whenDisabledByProperty_thenNoAutoConfiguration() {
        contextRunner
                .withPropertyValues("app.infra.resilience.enabled=false")
                .run(context ->
                        assertThat(context).doesNotHaveBean(ResiliencePlatformProperties.class));
    }

    @Test
    void propertiesLoadedWithDefaults() {
        contextRunner.run(context -> {
            ResiliencePlatformProperties props = context.getBean(ResiliencePlatformProperties.class);
            assertThat(props.enabled()).isTrue();
            assertThat(props.resilience4jEnabled()).isFalse();
        });
    }

    @Test
    void propertiesCanBeOverridden() {
        contextRunner
                .withPropertyValues("app.infra.resilience.resilience4j-enabled=true")
                .run(context -> {
                    ResiliencePlatformProperties props = context.getBean(ResiliencePlatformProperties.class);
                    assertThat(props.resilience4jEnabled()).isTrue();
                });
    }
}
