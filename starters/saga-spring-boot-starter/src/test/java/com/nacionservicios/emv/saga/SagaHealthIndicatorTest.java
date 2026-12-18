package com.nacionservicios.emv.saga;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.EnumMap;
import org.junit.jupiter.api.Test;
import org.springframework.boot.health.contributor.Status;

class SagaHealthIndicatorTest {

    private SagaHealthIndicator indicator(long failed, int max) {
        var orchestrator = mock(SagaOrchestrator.class);
        var counts = new EnumMap<SagaStatus, Long>(SagaStatus.class);
        for (var s : SagaStatus.values()) {
            counts.put(s, 0L);
        }
        counts.put(SagaStatus.FAILED, failed);
        when(orchestrator.countByStatus()).thenReturn(counts);
        return new SagaHealthIndicator(orchestrator, max);
    }

    @Test
    void health_whenStuckSagasAreWithinTheLimit_thenUpWithTheCount() {
        var health = indicator(2, 5).health();

        assertThat(health.getStatus()).isEqualTo(Status.UP);
        assertThat(health.getDetails()).containsEntry("stuck", 2L);
    }

    @Test
    void health_whenStuckSagasExceedTheLimit_thenDown() {
        assertThat(indicator(6, 5).health().getStatus()).isEqualTo(Status.DOWN);
    }
}
