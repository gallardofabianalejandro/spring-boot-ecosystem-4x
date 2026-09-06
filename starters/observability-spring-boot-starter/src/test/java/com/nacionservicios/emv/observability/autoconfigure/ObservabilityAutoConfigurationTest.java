package com.nacionservicios.emv.observability.autoconfigure;

import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.micrometer.metrics.autoconfigure.MeterRegistryCustomizer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

class ObservabilityAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ObservabilityAutoConfiguration.class));

    @Test
    void meterRegistryCustomizer_whenEnabled_thenRegistersDefaultBean() {
        contextRunner.run(context ->
                assertThat(context).hasBean("applicationTagsMeterRegistryCustomizer"));
    }

    @Test
    void meterRegistryCustomizer_whenDisabledByProperty_thenNoBean() {
        contextRunner
                .withPropertyValues("app.infra.observability.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean("applicationTagsMeterRegistryCustomizer"));
    }

    @Test
    void meterRegistryCustomizer_whenUserBeanPresent_thenBacksOff() {
        contextRunner
                .withUserConfiguration(CustomCustomizerConfig.class)
                .run(context -> assertThat(context.getBean("applicationTagsMeterRegistryCustomizer"))
                        .isInstanceOf(CustomCustomizerConfig.MarkerCustomizer.class));
    }

    @Configuration
    static class CustomCustomizerConfig {

        @Bean
        MeterRegistryCustomizer<MeterRegistry> applicationTagsMeterRegistryCustomizer() {
            return new MarkerCustomizer();
        }

        /** Test double distinto del lambda default, solo para probar el back-off. */
        static class MarkerCustomizer implements MeterRegistryCustomizer<MeterRegistry> {
            @Override
            public void customize(MeterRegistry registry) {
            }
        }
    }
}
