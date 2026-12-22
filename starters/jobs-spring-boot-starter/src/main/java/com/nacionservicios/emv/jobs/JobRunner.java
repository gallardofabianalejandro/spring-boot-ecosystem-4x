package com.nacionservicios.emv.jobs;

import com.nacionservicios.emv.core.lifecycle.PollingLifecycle;
import java.time.Duration;

/** Ejecuta los trabajos vencidos cada poll-interval, vaciando lo vencido en cada ciclo. */
public class JobRunner extends PollingLifecycle {

    private static final int MAX_ROUNDS = 20;

    private final JobQueue queue;

    public JobRunner(JobQueue queue, Duration pollInterval) {
        super("job-runner", pollInterval);
        this.queue = queue;
    }

    @Override
    protected void cycle() {
        for (int i = 0; i < MAX_ROUNDS && isRunning() && queue.runDue() > 0; i++) {
            // sigue mientras haya trabajos vencidos
        }
    }
}
