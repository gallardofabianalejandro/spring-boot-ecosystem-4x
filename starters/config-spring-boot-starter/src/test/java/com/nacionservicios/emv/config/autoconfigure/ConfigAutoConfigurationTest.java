package com.nacionservicios.emv.config.autoconfigure;

import com.nacionservicios.emv.config.support.ConfigRefreshSupport;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

class ConfigAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ConfigAutoConfiguration.class));

    @Test
    void whenConfigEnabled_thenRegistersConfigRefreshSupport() {
        contextRunner
                .withPropertyValues("app.infra.config.enabled=true")
                .run(context -> {
                    assertThat(context).hasSingleBean(ConfigRefreshSupport.class);
                    assertThat(context).hasSingleBean(ConfigAutoConfiguration.ConfigurationChangeNotifier.class);
                });
    }

    @Test
    void whenConfigDisabled_thenNoConfigRefreshSupport() {
        contextRunner
                .withPropertyValues("app.infra.config.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(ConfigRefreshSupport.class));
    }

    @Test
    void whenCustomConfigRefreshSupportPresent_thenBacksOff() {
        contextRunner
                .withUserConfiguration(CustomConfigRefreshConfig.class)
                .withPropertyValues("app.infra.config.enabled=true")
                .run(context -> assertThat(context.getBean(ConfigRefreshSupport.class))
                        .isInstanceOf(CustomConfigRefreshConfig.MarkerConfigRefreshSupport.class));
    }

    @Test
    void propertiesAreBound() {
        contextRunner
                .withPropertyValues(
                        "app.infra.config.enabled=true",
                        "app.infra.config.refresh-on-change-event=false"
                )
                .run(context -> {
                    ConfigProperties props = context.getBean(ConfigProperties.class);
                    assertThat(props.enabled()).isTrue();
                    assertThat(props.refreshOnChangeEvent()).isFalse();
                });
    }

    @Test
    void propertiesHaveDefaults() {
        contextRunner
                .run(context -> {
                    ConfigProperties props = context.getBean(ConfigProperties.class);
                    assertThat(props.enabled()).isTrue();
                    assertThat(props.refreshOnChangeEvent()).isTrue();
                });
    }

    @Configuration
    static class CustomConfigRefreshConfig {

        @Bean
        ConfigRefreshSupport configRefreshSupport(org.springframework.core.env.Environment environment) {
            return new MarkerConfigRefreshSupport(environment);
        }

        static class MarkerConfigRefreshSupport extends ConfigRefreshSupport {
            MarkerConfigRefreshSupport(org.springframework.core.env.Environment environment) {
                super(environment);
            }
        }
    }
}
