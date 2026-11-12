package com.nacionservicios.emv.jwt.autoconfigure;

import com.nacionservicios.emv.jwt.filter.JwtAuthFilter;
import com.nacionservicios.emv.jwt.token.JwtTokenService;
import com.nacionservicios.emv.security.autoconfigure.SecurityAutoConfiguration;
import com.nacionservicios.emv.security.filter.ApiKeyAuthFilter;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

import static org.assertj.core.api.Assertions.assertThat;

class JwtAutoConfigurationTest {

    private static final String SECRET = "app.infra.jwt.secret=0123456789-0123456789-0123456789-ab";

    private final WebApplicationContextRunner runner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(SecurityAutoConfiguration.class, JwtAutoConfiguration.class));

    @Test
    void whenModeJwtWithSecret_thenRegistersServiceAndFilter() {
        runner.withPropertyValues("app.infra.security.mode=jwt", SECRET).run(context -> {
            assertThat(context).hasSingleBean(JwtTokenService.class);
            assertThat(context).hasSingleBean(JwtAuthFilter.class);
        });
    }

    @Test
    void whenModeDefault_thenNothingJwtRegistered() {
        runner.withPropertyValues(SECRET).run(context -> {
            assertThat(context).doesNotHaveBean(JwtTokenService.class);
            assertThat(context).doesNotHaveBean(JwtAuthFilter.class);
        });
    }

    @Test
    void whenModeApiKey_thenNothingJwtRegistered() {
        runner.withPropertyValues("app.infra.security.mode=api-key", SECRET)
                .run(context -> assertThat(context).doesNotHaveBean(JwtAuthFilter.class));
    }

    @Test
    void whenModeOidc_thenNothingJwtRegistered() {
        runner.withPropertyValues("app.infra.security.mode=oidc", SECRET).run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).doesNotHaveBean(JwtTokenService.class);
            assertThat(context).doesNotHaveBean(JwtAuthFilter.class);
        });
    }

    @Test
    void whenModeJwtWithoutSecret_thenContextFails() {
        runner.withPropertyValues("app.infra.security.mode=jwt")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void whenModeJwtWithShortSecret_thenContextFails() {
        runner.withPropertyValues("app.infra.security.mode=jwt", "app.infra.jwt.secret=short")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void whenJwtDisabled_thenNothingRegistered() {
        runner.withPropertyValues("app.infra.security.mode=jwt", "app.infra.jwt.enabled=false", SECRET)
                .run(context -> assertThat(context).doesNotHaveBean(JwtAuthFilter.class));
    }

    @Test
    void whenModeJwtAndApiKeyEnabled_thenOnlyJwtFilterPresent() {
        runner.withPropertyValues("app.infra.security.mode=jwt", SECRET,
                        "app.infra.security.api-key.enabled=true", "app.infra.security.api-key.value=k")
                .run(context -> {
                    assertThat(context).hasSingleBean(JwtAuthFilter.class);
                    assertThat(context).doesNotHaveBean(ApiKeyAuthFilter.class);
                });
    }

    @Test
    void whenCustomTokenServiceDefined_thenBacksOff() {
        runner.withUserConfiguration(CustomConfig.class)
                .withPropertyValues("app.infra.security.mode=jwt", SECRET)
                .run(context -> assertThat(context.getBean(JwtTokenService.class))
                        .isInstanceOf(CustomConfig.MarkerTokenService.class));
    }

    @Test
    void defaults_areSensible() {
        runner.withPropertyValues("app.infra.security.mode=jwt", SECRET).run(context -> {
            var props = context.getBean(JwtProperties.class);
            assertThat(props.accessTokenTtl().toMinutes()).isEqualTo(15);
            assertThat(props.refreshTokenTtl().toDays()).isEqualTo(7);
            assertThat(props.issuer()).isEqualTo("ecosystem");
            assertThat(props.excludedPaths()).contains("/api/auth/login", "/api/auth/refresh", "/api/auth/logout");
        });
    }

    @Configuration
    static class CustomConfig {
        @Bean
        JwtTokenService jwtTokenService(JwtProperties props) {
            return new MarkerTokenService(props);
        }

        static class MarkerTokenService extends JwtTokenService {
            MarkerTokenService(JwtProperties props) {
                super(props, Clock.systemUTC());
            }
        }
    }
}
