package com.nacionservicios.emv.core.idempotency;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class IdempotentExecutorTest {

    private static final ResultCodec<Integer> INT = new ResultCodec<>() {
        public String encode(Integer value) {
            return Integer.toString(value);
        }

        public Integer decode(String text) {
            return Integer.valueOf(text);
        }
    };

    private final IdempotentExecutor executor = new IdempotentExecutor(new InMemoryIdempotentRequestStore(),
            Duration.ofMinutes(5), Duration.ofHours(24));

    @Test
    void execute_whenFirstTime_thenRunsTheActionAndReturnsItsResult() {
        var counter = new AtomicInteger();

        var result = executor.execute("k1", "fp", counter::incrementAndGet, INT);

        assertThat(result.value()).isEqualTo(1);
        assertThat(result.replayed()).isFalse();
    }

    @Test
    void execute_whenRepeatedWithSameKeyAndFingerprint_thenReturnsTheStoredResultWithoutRunningAgain() {
        var counter = new AtomicInteger();
        executor.execute("k1", "fp", counter::incrementAndGet, INT);

        var again = executor.execute("k1", "fp", counter::incrementAndGet, INT);

        assertThat(again.value()).isEqualTo(1);
        assertThat(again.replayed()).isTrue();
        assertThat(counter).hasValue(1);
    }

    @Test
    void execute_whenSameKeyButDifferentFingerprint_thenConflictAndTheActionDoesNotRun() {
        var counter = new AtomicInteger();
        executor.execute("k1", "fp-a", counter::incrementAndGet, INT);

        assertThatThrownBy(() -> executor.execute("k1", "fp-b", counter::incrementAndGet, INT))
                .isInstanceOf(IdempotencyConflictException.class);
        assertThat(counter).hasValue(1);
    }

    @Test
    void execute_whenTheActionFails_thenTheKeyIsReleasedAndARetryRuns() {
        var counter = new AtomicInteger();
        assertThatThrownBy(() -> executor.execute("k1", "fp", () -> {
            counter.incrementAndGet();
            throw new IllegalStateException("boom");
        }, INT)).isInstanceOf(IllegalStateException.class);

        var retried = executor.execute("k1", "fp", counter::incrementAndGet, INT);

        assertThat(retried.replayed()).isFalse();
        assertThat(retried.value()).isEqualTo(2);
    }

    @Test
    void execute_whenAnotherRequestIsStillRunning_thenFailsAsInProgress() throws Exception {
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        try (var pool = Executors.newSingleThreadExecutor()) {
            var first = pool.submit(() -> executor.execute("k1", "fp", () -> {
                started.countDown();
                await(release);
                return 1;
            }, INT));
            assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();

            assertThatThrownBy(() -> executor.execute("k1", "fp", () -> 2, INT))
                    .isInstanceOf(RequestInProgressException.class);

            release.countDown();
            assertThat(first.get(5, TimeUnit.SECONDS).value()).isEqualTo(1);
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Test
    void fingerprint_whenSameParts_thenSameHashAndDifferentPartsDifferentHash() {
        assertThat(Fingerprint.of("pay", 100, "ARS")).isEqualTo(Fingerprint.of("pay", 100, "ARS"));
        assertThat(Fingerprint.of("pay", 100, "ARS")).isNotEqualTo(Fingerprint.of("pay", 101, "ARS"));
        assertThat(Fingerprint.of("ab", "c")).isNotEqualTo(Fingerprint.of("a", "bc"));
    }

    @Test
    void execute_whenTheCompletedKeyExpired_thenRunsAgain() {
        var clock = new MutableClock();
        var store = new InMemoryIdempotentRequestStore(clock);
        var short_ = new IdempotentExecutor(store, Duration.ofMinutes(5), Duration.ofMinutes(10));
        var counter = new AtomicInteger();
        short_.execute("k1", "fp", counter::incrementAndGet, INT);

        clock.advance(Duration.ofMinutes(11));
        var after = short_.execute("k1", "fp", counter::incrementAndGet, INT);

        assertThat(after.replayed()).isFalse();
        assertThat(after.value()).isEqualTo(2);
    }

    static final class MutableClock extends java.time.Clock {
        private java.time.Instant now = java.time.Instant.parse("2026-12-13T00:00:00Z");

        void advance(Duration d) {
            now = now.plus(d);
        }

        public java.time.ZoneId getZone() {
            return java.time.ZoneOffset.UTC;
        }

        public java.time.Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        public java.time.Instant instant() {
            return now;
        }
    }
}
