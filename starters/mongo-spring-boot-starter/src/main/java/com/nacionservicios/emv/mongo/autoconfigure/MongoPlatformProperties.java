package com.nacionservicios.emv.mongo.autoconfigure;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Properties del starter de MongoDB, prefijo unificado {@code app.infra.mongo}.
 * Controla habilitación general del starter y de la auditoría automática.
 */
@ConfigurationProperties(prefix = "app.infra.mongo")
public record MongoPlatformProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("true") boolean auditingEnabled
) {
}
