package com.nacionservicios.emv.observability.autoconfigure;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Prefijo unificado {@code app.infra.observability} (ver contrato de starter,
 * punto 5). Record con {@code @DefaultValue} del binder.
 */
@ConfigurationProperties(prefix = "app.infra.observability")
public record ObservabilityProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("true") boolean actuatorProbesEnabled,
        @DefaultValue("true") boolean timedUseCasesEnabled
) {
}
