package com.nacionservicios.emv.core.lifecycle;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class PollingLifecycleTest {

    private final Semaphore cycles = new Semaphore(0);
    private volatile boolean fail;

    private final PollingLifecycle polling = new PollingLifecycle("test-polling", Duration.ofHours(1)) {
        @Override
        protected void cycle() {
            cycles.release();
            if (fail) {
                throw new IllegalStateException("boom");
            }
        }
    };

    @AfterEach
    void stop() {
        polling.stop();
    }

    private boolean ran() throws InterruptedException {
        return cycles.tryAcquire(2, TimeUnit.SECONDS);
    }

    @Test
    void wake_whenRunning_thenRunsACycleWithoutWaitingForTheInterval() throws Exception {
        polling.start();
        assertThat(ran()).isTrue();

        polling.wake();

        assertThat(ran()).isTrue();
    }

    @Test
    void wake_whenACycleFailed_thenKeepsRunning() throws Exception {
        fail = true;
        polling.start();
        assertThat(ran()).isTrue();

        polling.wake();

        assertThat(ran()).isTrue();
    }

    @Test
    void wake_whenStopped_thenDoesNothing() throws Exception {
        polling.start();
        assertThat(ran()).isTrue();
        polling.stop();

        polling.wake();

        assertThat(cycles.tryAcquire(200, TimeUnit.MILLISECONDS)).isFalse();
        assertThat(polling.isRunning()).isFalse();
    }

    @Test
    void maintenance_whenScheduled_thenRunsOnItsOwnInterval() throws Exception {
        var maintained = new Semaphore(0);
        polling.maintenance(Duration.ofMillis(20), maintained::release);

        polling.start();

        assertThat(maintained.tryAcquire(2, 2, TimeUnit.SECONDS)).isTrue();
    }
}
