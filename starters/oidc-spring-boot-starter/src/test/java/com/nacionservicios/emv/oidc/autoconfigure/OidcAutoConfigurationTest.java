package com.nacionservicios.emv.oidc.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import com.nacionservicios.emv.oidc.converter.ClaimRolesConverter;
import com.nacionservicios.emv.oidc.converter.OidcJwtAuthenticationConverter;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jwt.Jwt;

class OidcAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(OidcAutoConfiguration.class));

    private static Jwt jwt(Map<String, Object> claims) {
        var builder = Jwt.withTokenValue("t").header("alg", "RS256").issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60)).subject("s");
        claims.forEach(builder::claim);
        return builder.build();
    }

    @Test
    void whenModeOidc_thenRegistersConverters() {
        runner.withPropertyValues("app.infra.security.mode=oidc").run(context -> {
            assertThat(context).hasSingleBean(ClaimRolesConverter.class);
            assertThat(context).hasSingleBean(OidcJwtAuthenticationConverter.class);
        });
    }

    @Test
    void whenModeDefault_thenNothingRegistered() {
        runner.run(context -> assertThat(context).doesNotHaveBean(OidcJwtAuthenticationConverter.class));
    }

    @Test
    void whenModeJwt_thenNothingRegistered() {
        runner.withPropertyValues("app.infra.security.mode=jwt")
                .run(context -> assertThat(context).doesNotHaveBean(OidcJwtAuthenticationConverter.class));
    }

    @Test
    void whenOidcDisabled_thenNothingRegistered() {
        runner.withPropertyValues("app.infra.security.mode=oidc", "app.infra.oidc.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(OidcJwtAuthenticationConverter.class));
    }

    @Test
    void whenModeOidc_thenDefaultsReadKeycloakRealmRolesAndPreferredUsername() {
        runner.withPropertyValues("app.infra.security.mode=oidc").run(context -> {
            var auth = context.getBean(OidcJwtAuthenticationConverter.class).convert(jwt(Map.of(
                    "preferred_username", "ana", "realm_access", Map.of("roles", List.of("ADMIN")))));

            assertThat(auth.getName()).isEqualTo("ana");
            assertThat(auth.getAuthorities()).extracting(Object::toString).containsExactly("ROLE_ADMIN");
        });
    }

    @Test
    void whenClientIdConfigured_thenClientRolesAreReadToo() {
        runner.withPropertyValues("app.infra.security.mode=oidc", "app.infra.oidc.client-id=ecosystem-api").run(context -> {
            var auth = context.getBean(OidcJwtAuthenticationConverter.class).convert(jwt(Map.of(
                    "realm_access", Map.of("roles", List.of("USER")),
                    "resource_access", Map.of("ecosystem-api", Map.of("roles", List.of("REPORTER"))))));

            assertThat(auth.getAuthorities()).extracting(Object::toString)
                    .containsExactlyInAnyOrder("ROLE_USER", "ROLE_REPORTER");
        });
    }

    @Test
    void whenCustomConverterDefined_thenBacksOff() {
        runner.withUserConfiguration(CustomConfig.class).withPropertyValues("app.infra.security.mode=oidc")
                .run(context -> assertThat(context.getBean(OidcJwtAuthenticationConverter.class))
                        .isInstanceOf(CustomConfig.MarkerConverter.class));
    }

    @Configuration
    static class CustomConfig {
        @Bean
        OidcJwtAuthenticationConverter oidcJwtAuthenticationConverter() {
            return new MarkerConverter();
        }

        static class MarkerConverter extends OidcJwtAuthenticationConverter {
            MarkerConverter() {
                super(new ClaimRolesConverter(List.of("x"), "R_"), "sub");
            }
        }
    }
}
