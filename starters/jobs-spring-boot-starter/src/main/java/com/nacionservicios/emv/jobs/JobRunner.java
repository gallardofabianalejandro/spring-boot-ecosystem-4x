package com.nacionservicios.emv.jobs;

import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;

/** Ejecuta los trabajos vencidos cada poll-interval (vaciando lo vencido en cada ciclo); al detenerse termina el ciclo en curso. */
public class JobRunner implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(JobRunner.class);
    private static final int MAX_ROUNDS = 20;

    private final JobQueue queue;
    private final Duration pollInterval;
    private ScheduledExecutorService executor;
    private volatile boolean running;

    public JobRunner(JobQueue queue, Duration pollInterval) {
        this.queue = queue;
        this.pollInterval = pollInterval;
    }

    @Override
    public synchronized void start() {
        if (running) {
            return;
        }
        executor = Executors.newSingleThreadScheduledExecutor(r -> Thread.ofPlatform().name("job-runner").daemon(true).unstarted(r));
        executor.scheduleWithFixedDelay(this::tick, 0, pollInterval.toMillis(), TimeUnit.MILLISECONDS);
        running = true;
    }

    private void tick() {
        try {
            for (int i = 0; i < MAX_ROUNDS && running && queue.runDue() > 0; i++) {
                // sigue mientras haya trabajos vencidos
            }
        } catch (RuntimeException e) {
            log.warn("Jobs: fallo el ciclo del runner, se reintenta", e);
        }
    }

    @Override
    public synchronized void stop() {
        if (!running) {
            return;
        }
        running = false;
        executor.shutdown();
        try {
            if (!executor.awaitTermination(10, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public boolean isRunning() {
        return running;
    }
}
