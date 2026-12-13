package com.nacionservicios.emv.outbox;

import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;

/** Ejecuta el relay cada poll-interval y limpia cada minuto; al detenerse termina el lote en curso y no toma otro. */
public class OutboxRelayRunner implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelayRunner.class);
    private static final Duration CLEANUP_EVERY = Duration.ofMinutes(1);

    private final OutboxRelay relay;
    private final Duration pollInterval;
    private ScheduledExecutorService executor;
    private volatile boolean running;
    private long lastCleanupNanos;

    public OutboxRelayRunner(OutboxRelay relay, Duration pollInterval) {
        this.relay = relay;
        this.pollInterval = pollInterval;
    }

    @Override
    public synchronized void start() {
        if (running) {
            return;
        }
        executor = Executors.newSingleThreadScheduledExecutor(r -> Thread.ofPlatform().name("outbox-relay").daemon(true).unstarted(r));
        lastCleanupNanos = System.nanoTime();
        executor.scheduleWithFixedDelay(this::tick, 0, pollInterval.toMillis(), TimeUnit.MILLISECONDS);
        running = true;
    }

    private void tick() {
        try {
            relay.poll();
            if (System.nanoTime() - lastCleanupNanos > CLEANUP_EVERY.toNanos()) {
                lastCleanupNanos = System.nanoTime();
                relay.cleanup();
            }
        } catch (RuntimeException e) {
            log.warn("Outbox: fallo el ciclo del relay, se reintenta", e);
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
