package com.nacionservicios.emv.security.autoconfigure;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.util.List;

/**
 * Properties del starter de seguridad, prefijo unificado {@code app.infra.security}
 * (ver contrato de starter, punto 5). Consolidación de patrones de
 * reconciliation_reporting_svc (ConfigurationProperties) y TheOneReconcilliator (Value).
 */
@ConfigurationProperties(prefix = "app.infra.security")
public record SecurityProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("api-key") Mode mode,
        ApiKey apiKey,
        Resource resource
) {

    /** Mecanismo de autenticación activo. Solo uno a la vez. */
    public enum Mode {
        API_KEY,
        JWT,
        OIDC,
        /** Servicio que solo valida access tokens emitidos por otro (ADR-016). */
        RESOURCE
    }

    public record ApiKey(
            @DefaultValue("false") boolean enabled,
            @DefaultValue("X-API-Key") String headerName,
            String value,
            @DefaultValue({
                "/swagger-ui.html",
                "/swagger-ui/**",
                "/v3/api-docs/**",
                "/swagger-resources/**",
                "/webjars/**",
                "/swagger-ui/index.html",
                "/v3/api-docs.yaml",
                "/actuator/**"
            }) List<String> excludedPaths
    ) {
    }

    /**
     * Modo {@code resource}: valida el access token con el JWKS de quien lo emite (RS256, {@code typ: at+jwt}) o,
     * solo en local/test, con un secreto HS256 compartido ({@code secret}, deprecado).
     */
    public record Resource(
            String jwksUri,
            @DefaultValue("ecosystem") String issuer,
            String audience,
            @Deprecated String secret,
            @DefaultValue("roles") String rolesClaim,
            @DefaultValue("/api/**") String protectedPath,
            @DefaultValue({
                "/error",
                "/actuator/health/**",
                "/actuator/info",
                "/v3/api-docs/**",
                "/swagger-ui/**",
                "/swagger-ui.html"
            }) List<String> publicPaths
    ) {
    }
}
