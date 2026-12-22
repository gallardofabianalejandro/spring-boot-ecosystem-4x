package com.nacionservicios.emv.saga;

import com.nacionservicios.emv.core.lifecycle.PollingLifecycle;
import java.time.Duration;

/** Avanza las sagas cada poll-interval, vaciando lo vencido en cada ciclo, y purga las terminadas. */
public class SagaRunner extends PollingLifecycle {

    private static final int MAX_ROUNDS = 20;

    private final SagaOrchestrator orchestrator;

    public SagaRunner(SagaOrchestrator orchestrator, SagaProperties props) {
        this(orchestrator, props.pollInterval());
        var retention = props.retention();
        if (!retention.isZero() && !retention.isNegative() && props.purgeBatchSize() > 0) {
            maintenance(props.purgeInterval(), () -> purge(retention, props.purgeBatchSize()));
        }
    }

    /** Sin limpieza de sagas terminadas. */
    public SagaRunner(SagaOrchestrator orchestrator, Duration pollInterval) {
        super("saga-runner", pollInterval);
        this.orchestrator = orchestrator;
    }

    @Override
    protected void cycle() {
        for (int i = 0; i < MAX_ROUNDS && isRunning() && orchestrator.runDue() > 0; i++) {
            // sigue mientras haya sagas vencidas
        }
    }

    private void purge(Duration retention, int batchSize) {
        int deleted = orchestrator.purge(retention, batchSize);
        if (deleted > 0) {
            org.slf4j.LoggerFactory.getLogger(SagaRunner.class)
                    .info("Saga: se borraron {} sagas terminadas con mas de {} de antiguedad", deleted, retention);
        }
    }
}
