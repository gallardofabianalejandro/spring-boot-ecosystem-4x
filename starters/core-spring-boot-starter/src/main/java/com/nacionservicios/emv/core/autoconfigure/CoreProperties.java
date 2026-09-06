package com.nacionservicios.emv.core.autoconfigure;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * Properties del starter base, prefijo unificado {@code app.infra.<dominio>}
 * (ver contrato de starter, punto 5). A diferencia de los tres starters 3.x
 * actuales — que simulan defaults con un constructor sin argumentos — usa
 * {@code @DefaultValue} del binder, la forma idiomática con records.
 */
@ConfigurationProperties(prefix = "app.infra.core")
public record CoreProperties(
        @DefaultValue("true") boolean enabled,
        Mdc mdc,
        Idempotency idempotency,
        Shutdown shutdown
) {

    public record Mdc(
            @DefaultValue("true") boolean enabled
    ) {
    }

    public record Idempotency(
            @DefaultValue("true") boolean enabled,
            @DefaultValue("PT10M") Duration defaultTtl
    ) {
    }

    public record Shutdown(
            @DefaultValue("true") boolean enabled
    ) {
    }
}
