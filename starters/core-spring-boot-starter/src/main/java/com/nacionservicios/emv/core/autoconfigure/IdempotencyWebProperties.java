package com.nacionservicios.emv.core.autoconfigure;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Propiedades de {@code @Idempotent} en controladores MVC, prefijo {@code app.infra.idempotency.web}. */
@ConfigurationProperties(prefix = "app.infra.idempotency.web")
public record IdempotencyWebProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("Idempotency-Key") String header
) {
}
