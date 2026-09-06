package com.nacionservicios.emv.resilience.autoconfigure;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Configuración de patrones de resiliencia (circuit breaker, retry, rate limit).
 * Propiedades de infraestructura compartida.
 *
 * <p>Prefijo: {@code app.infra.resilience}
 */
@ConfigurationProperties(prefix = "app.infra.resilience")
public record ResiliencePlatformProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("false") boolean resilience4jEnabled
) {
}
