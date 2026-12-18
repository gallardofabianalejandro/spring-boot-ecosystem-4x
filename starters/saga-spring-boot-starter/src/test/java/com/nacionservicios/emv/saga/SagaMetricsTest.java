package com.nacionservicios.emv.saga;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.util.EnumMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SagaMetricsTest {

    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();

    @Test
    void observer_whenAStepRuns_thenRecordsATimerByTypeStepKindAndOutcome() {
        new MicrometerSagaObserver(registry).step("checkout", "charge", "EXECUTE", "RETRY", Duration.ofMillis(40));

        var timer = registry.get("saga.step").tags("type", "checkout", "step", "charge", "kind", "EXECUTE", "outcome", "RETRY").timer();
        assertThat(timer.count()).isEqualTo(1);
        assertThat(timer.totalTime(java.util.concurrent.TimeUnit.MILLISECONDS)).isGreaterThanOrEqualTo(40);
    }

    @Test
    void gauges_whenSagasExist_thenExposeTheCountPerStatus() {
        var orchestrator = mock(SagaOrchestrator.class);
        Map<SagaStatus, Long> counts = new EnumMap<>(SagaStatus.class);
        for (var s : SagaStatus.values()) {
            counts.put(s, 0L);
        }
        counts.put(SagaStatus.FAILED, 3L);
        when(orchestrator.countByStatus()).thenReturn(counts);

        new SagaGauges(orchestrator).bindTo(registry);

        assertThat(registry.get("saga.instances").tag("status", "FAILED").gauge().value()).isEqualTo(3.0);
        assertThat(registry.get("saga.instances").tag("status", "WAITING").gauge().value()).isZero();
    }
}
