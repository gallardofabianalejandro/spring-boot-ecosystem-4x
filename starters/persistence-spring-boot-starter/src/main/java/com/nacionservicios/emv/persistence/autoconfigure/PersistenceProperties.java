package com.nacionservicios.emv.persistence.autoconfigure;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Prefijo unificado {@code app.infra.persistence}. La auditoria JPA se puede
 * apagar sin apagar el resto del starter (por ejemplo, para tests que arman
 * su propio {@code AuditorAware}).
 */
@ConfigurationProperties(prefix = "app.infra.persistence")
public record PersistenceProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("true") boolean auditingEnabled,
        Idempotency idempotency
) {

    public record Idempotency(
            @DefaultValue("false") boolean enabled,
            @DefaultValue("idempotency_keys") String tableName
    ) {
    }
}
