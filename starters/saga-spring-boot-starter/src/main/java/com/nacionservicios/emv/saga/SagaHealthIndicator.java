package com.nacionservicios.emv.saga;

import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;

/**
 * Sagas atascadas (FAILED): UP con el conteo, DOWN si superan {@code maxStuck}. No participa de los grupos de liveness
 * ni readiness por defecto: una saga atascada pide a una persona, no reiniciar el pod.
 */
public class SagaHealthIndicator implements HealthIndicator {

    private final SagaOrchestrator orchestrator;
    private final int maxStuck;

    public SagaHealthIndicator(SagaOrchestrator orchestrator, int maxStuck) {
        this.orchestrator = orchestrator;
        this.maxStuck = maxStuck;
    }

    @Override
    public Health health() {
        long stuck = orchestrator.countByStatus().getOrDefault(SagaStatus.FAILED, 0L);
        var builder = stuck > maxStuck ? Health.down() : Health.up();
        return builder.withDetail("stuck", stuck).withDetail("maxStuck", maxStuck).build();
    }
}
