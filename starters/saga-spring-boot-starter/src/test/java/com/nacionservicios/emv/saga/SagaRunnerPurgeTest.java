package com.nacionservicios.emv.saga;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;

class SagaRunnerPurgeTest {

    private SagaProperties props(Duration retention) {
        return new SagaProperties(true, Duration.ofMillis(10), 10, Duration.ofSeconds(30), 3, Duration.ofSeconds(1),
                Duration.ofSeconds(30), retention, Duration.ofMillis(20), 7, 5);
    }

    @Test
    void runner_whenRetentionIsSet_thenPurgesFinishedSagasPeriodically() {
        var orchestrator = mock(SagaOrchestrator.class);
        var runner = new SagaRunner(orchestrator, props(Duration.ofDays(1)));

        runner.start();
        try {
            verify(orchestrator, timeout(3000).atLeast(2)).purge(Duration.ofDays(1), 7);
        } finally {
            runner.stop();
        }
    }

    @Test
    void runner_whenRetentionIsZero_thenNeverPurges() {
        var orchestrator = mock(SagaOrchestrator.class);
        var runner = new SagaRunner(orchestrator, props(Duration.ZERO));

        runner.start();
        try {
            verify(orchestrator, timeout(300).atLeastOnce()).runDue();
            verify(orchestrator, never()).purge(ArgumentMatchers.any(), ArgumentMatchers.anyInt());
        } finally {
            runner.stop();
        }
    }
}
