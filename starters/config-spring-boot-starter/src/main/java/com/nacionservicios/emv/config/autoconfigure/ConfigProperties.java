package com.nacionservicios.emv.config.autoconfigure;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Properties del starter de configuración dinámica, prefijo unificado {@code app.infra.config}.
 * Soporta refresco de propiedades desde Spring Cloud Config.
 */
@ConfigurationProperties(prefix = "app.infra.config")
public record ConfigProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("true") boolean refreshOnChangeEvent
) {
}
