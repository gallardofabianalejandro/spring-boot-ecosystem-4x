package com.nacionservicios.emv.saga;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * {@code retention}: cuanto se conserva una saga COMPLETED o COMPENSATED (con su log) antes de borrarla; cero la
 * conserva siempre. {@code maxStuck}: sagas FAILED a partir de las cuales el health pasa a DOWN.
 */
@ConfigurationProperties(prefix = "app.infra.saga")
public record SagaProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("500ms") Duration pollInterval,
        @DefaultValue("10") int batchSize,
        @DefaultValue("30s") Duration lease,
        @DefaultValue("5") int maxAttempts,
        @DefaultValue("1s") Duration initialBackoff,
        @DefaultValue("1m") Duration maxBackoff,
        @DefaultValue("30d") Duration retention,
        @DefaultValue("1h") Duration purgeInterval,
        @DefaultValue("500") int purgeBatchSize,
        @DefaultValue("5") int maxStuck) {
}
