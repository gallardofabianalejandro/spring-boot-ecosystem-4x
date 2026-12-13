package com.nacionservicios.emv.security.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.web.SecurityFilterChain;

class ResourceModeAutoConfigurationTest {

    private final WebApplicationContextRunner runner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(SecurityAutoConfiguration.class))
            .withUserConfiguration(WebSecurityConfig.class);

    @Configuration
    @EnableWebSecurity
    static class WebSecurityConfig {
    }

    @Configuration
    static class CustomChainConfig {
        @Bean
        SecurityFilterChain custom(HttpSecurity http) throws Exception {
            return http.build();
        }
    }

    @Test
    void whenModeResource_withJwks_thenRegistersDecoderAndDefaultChain() {
        runner.withPropertyValues("app.infra.security.mode=resource",
                        "app.infra.security.resource.jwks-uri=http://localhost:1/.well-known/jwks.json")
                .run(context -> {
                    assertThat(context).hasSingleBean(JwtDecoder.class);
                    assertThat(context).hasSingleBean(SecurityFilterChain.class);
                });
    }

    @Test
    void whenModeResource_withoutJwksNorSecret_thenFailsAtStartup() {
        runner.withPropertyValues("app.infra.security.mode=resource")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void whenCustomChainPresent_thenDefaultChainBacksOff() {
        runner.withUserConfiguration(CustomChainConfig.class)
                .withPropertyValues("app.infra.security.mode=resource",
                        "app.infra.security.resource.jwks-uri=http://localhost:1/.well-known/jwks.json")
                .run(context -> {
                    assertThat(context).hasSingleBean(SecurityFilterChain.class);
                    assertThat(context.getBeansOfType(SecurityFilterChain.class)).containsKey("custom");
                });
    }

    @Test
    void whenModeIsNotResource_thenNoResourceBeans() {
        runner.withPropertyValues("app.infra.security.mode=api-key")
                .run(context -> assertThat(context).doesNotHaveBean(JwtDecoder.class));
    }
}
