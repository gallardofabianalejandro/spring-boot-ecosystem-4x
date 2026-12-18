package com.nacionservicios.emv.saga;

import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;

/** Avanza las sagas cada poll-interval (vaciando lo vencido en cada ciclo); al detenerse termina el ciclo en curso. */
public class SagaRunner implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(SagaRunner.class);
    private static final int MAX_ROUNDS = 20;

    private final SagaOrchestrator orchestrator;
    private final Duration pollInterval;
    private final Duration retention;
    private final Duration purgeInterval;
    private final int purgeBatchSize;
    private ScheduledExecutorService executor;
    private volatile boolean running;

    public SagaRunner(SagaOrchestrator orchestrator, SagaProperties props) {
        this(orchestrator, props.pollInterval(), props.retention(), props.purgeInterval(), props.purgeBatchSize());
    }

    /** Sin limpieza de sagas terminadas. */
    public SagaRunner(SagaOrchestrator orchestrator, Duration pollInterval) {
        this(orchestrator, pollInterval, Duration.ZERO, Duration.ofHours(1), 0);
    }

    private SagaRunner(SagaOrchestrator orchestrator, Duration pollInterval, Duration retention, Duration purgeInterval,
                       int purgeBatchSize) {
        this.orchestrator = orchestrator;
        this.pollInterval = pollInterval;
        this.retention = retention;
        this.purgeInterval = purgeInterval;
        this.purgeBatchSize = purgeBatchSize;
    }

    @Override
    public synchronized void start() {
        if (running) {
            return;
        }
        executor = Executors.newSingleThreadScheduledExecutor(r -> Thread.ofPlatform().name("saga-runner").daemon(true).unstarted(r));
        executor.scheduleWithFixedDelay(this::tick, 0, pollInterval.toMillis(), TimeUnit.MILLISECONDS);
        if (!retention.isZero() && !retention.isNegative() && purgeBatchSize > 0) {
            executor.scheduleWithFixedDelay(this::purge, purgeInterval.toMillis(), purgeInterval.toMillis(), TimeUnit.MILLISECONDS);
        }
        running = true;
    }

    private void tick() {
        try {
            for (int i = 0; i < MAX_ROUNDS && running && orchestrator.runDue() > 0; i++) {
                // sigue mientras haya sagas vencidas
            }
        } catch (RuntimeException e) {
            log.warn("Saga: fallo el ciclo del runner, se reintenta", e);
        }
    }

    private void purge() {
        try {
            int deleted = orchestrator.purge(retention, purgeBatchSize);
            if (deleted > 0) {
                log.info("Saga: se borraron {} sagas terminadas con mas de {} de antiguedad", deleted, retention);
            }
        } catch (RuntimeException e) {
            log.warn("Saga: fallo la limpieza de sagas terminadas, se reintenta", e);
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
