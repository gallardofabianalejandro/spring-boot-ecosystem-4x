package com.nacionservicios.emv.core.lifecycle;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;

/**
 * Base de los trabajadores por polling: un unico hilo ejecuta {@link #cycle()} cada intervalo o al llamar a
 * {@link #wake()}, y al detenerse termina el ciclo en curso y no toma otro.
 */
public abstract class PollingLifecycle implements SmartLifecycle {

    private static final Duration STOP_TIMEOUT = Duration.ofSeconds(10);

    private final Logger log = LoggerFactory.getLogger(getClass());
    private final String name;
    private final Duration interval;
    private final Map<Runnable, Duration> maintenance = new LinkedHashMap<>();
    private final AtomicBoolean wakePending = new AtomicBoolean();
    private volatile ScheduledExecutorService executor;
    private volatile boolean running;

    protected PollingLifecycle(String name, Duration interval) {
        this.name = name;
        this.interval = interval;
    }

    protected abstract void cycle();

    /** Tarea periodica secundaria en el mismo hilo; se registra antes de arrancar. */
    protected final void maintenance(Duration every, Runnable task) {
        maintenance.put(task, every);
    }

    /** Adelanta un ciclo sin esperar el intervalo; las llamadas pendientes se agrupan en una. */
    public void wake() {
        var current = executor;
        if (!running || current == null || !wakePending.compareAndSet(false, true)) {
            return;
        }
        try {
            current.execute(() -> {
                wakePending.set(false);
                safely(this::cycle);
            });
        } catch (RejectedExecutionException e) {
            wakePending.set(false);
        }
    }

    @Override
    public synchronized void start() {
        if (running) {
            return;
        }
        executor = Executors.newSingleThreadScheduledExecutor(r -> Thread.ofPlatform().name(name).daemon(true).unstarted(r));
        running = true;
        wakePending.set(false);
        executor.scheduleWithFixedDelay(() -> safely(this::cycle), 0, interval.toMillis(), TimeUnit.MILLISECONDS);
        maintenance.forEach((task, every) -> executor.scheduleWithFixedDelay(
                () -> safely(task), every.toMillis(), every.toMillis(), TimeUnit.MILLISECONDS));
    }

    private void safely(Runnable task) {
        try {
            task.run();
        } catch (RuntimeException e) {
            log.warn("{}: fallo el ciclo, se reintenta", name, e);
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
            if (!executor.awaitTermination(STOP_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS)) {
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
