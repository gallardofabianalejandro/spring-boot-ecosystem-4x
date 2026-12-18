package com.nacionservicios.emv.saga;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import java.util.Map;

/** Gauge `saga.instances` por estado; `FAILED` son las sagas que esperan a una persona. La consulta se cachea 5 s. */
public class SagaGauges implements MeterBinder {

    private static final long TTL_NANOS = 5_000_000_000L;

    private final SagaOrchestrator orchestrator;
    private Map<SagaStatus, Long> cached = Map.of();
    private long loadedAt;

    public SagaGauges(SagaOrchestrator orchestrator) {
        this.orchestrator = orchestrator;
    }

    @Override
    public void bindTo(MeterRegistry registry) {
        for (SagaStatus status : SagaStatus.values()) {
            Gauge.builder("saga.instances", () -> counts().getOrDefault(status, 0L))
                    .tag("status", status.name()).description("Sagas por estado").register(registry);
        }
    }

    private synchronized Map<SagaStatus, Long> counts() {
        long now = System.nanoTime();
        if (cached.isEmpty() || now - loadedAt > TTL_NANOS) {
            try {
                cached = orchestrator.countByStatus();
                loadedAt = now;
            } catch (RuntimeException e) {
                loadedAt = now;
            }
        }
        return cached;
    }
}
