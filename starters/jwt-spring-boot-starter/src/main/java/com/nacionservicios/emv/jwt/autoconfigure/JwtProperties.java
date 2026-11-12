package com.nacionservicios.emv.jwt.autoconfigure;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;
import java.util.List;

/**
 * Properties del starter JWT, prefijo {@code app.infra.jwt}. El secreto no tiene valor por defecto:
 * sin {@code secret} (mínimo 32 bytes) la aplicación no arranca en {@code mode=jwt}.
 */
@ConfigurationProperties(prefix = "app.infra.jwt")
public record JwtProperties(
        @DefaultValue("true") boolean enabled,
        String secret,
        @DefaultValue("ecosystem") String issuer,
        @DefaultValue("15m") Duration accessTokenTtl,
        @DefaultValue("7d") Duration refreshTokenTtl,
        @DefaultValue({
            "/api/auth/login",
            "/api/auth/refresh",
            "/api/auth/logout",
            "/api/auth/register",
            "/swagger-ui.html",
            "/swagger-ui/**",
            "/v3/api-docs/**",
            "/actuator/**"
        }) List<String> excludedPaths
) {
}
