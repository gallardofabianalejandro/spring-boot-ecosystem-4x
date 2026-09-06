package com.nacionservicios.emv.openapi.autoconfigure;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.util.List;

/**
 * Prefijo {@code app.infra.openapi}. Migrado del POJO mutable 3.x a record
 * con {@code @DefaultValue} del binder -- incluye nested records para
 * {@code contact}, {@code security.apiKey}, {@code servers} y {@code tags},
 * que en el 3.x se declaraban pero nunca se leian al construir el bean OpenAPI.
 */
@ConfigurationProperties(prefix = "app.infra.openapi")
public record ApiDocProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("API Documentation") String title,
        @DefaultValue("API Description") String description,
        @DefaultValue("1.0.0") String version,
        Contact contact,
        Security security,
        List<Server> servers,
        List<Tag> tags
) {

    public record Contact(
            @DefaultValue("API Support") String name,
            String email,
            String url
    ) {
    }

    public record Security(
            @DefaultValue("false") boolean enabled,
            ApiKey apiKey
    ) {
    }

    public record ApiKey(
            @DefaultValue("true") boolean enabled,
            @DefaultValue("apiKey") String type,
            @DefaultValue("X-API-Key") String headerName
    ) {
    }

    public record Server(String url, String description) {
    }

    public record Tag(String name, String description) {
    }
}
