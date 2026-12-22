package com.nacionservicios.emv.core.retry;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class BackoffTest {

    private final Backoff backoff = new Backoff(1001, Duration.ofSeconds(1), Duration.ofSeconds(5));

    @Test
    void next_whenAttemptsGrow_thenDoublesUpToTheMaximum() {
        assertThat(backoff.next(1)).contains(Duration.ofSeconds(1));
        assertThat(backoff.next(3)).contains(Duration.ofSeconds(4));
        assertThat(backoff.next(4)).contains(Duration.ofSeconds(5));
        assertThat(backoff.next(1000)).contains(Duration.ofSeconds(5));
    }

    @Test
    void next_whenAttemptReachesTheMaximum_thenEmpty() {
        assertThat(backoff.next(1000)).isPresent();
        assertThat(backoff.next(1001)).isEmpty();
    }
}
