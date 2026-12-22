package com.nacionservicios.emv.kafka.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import com.nacionservicios.emv.core.idempotency.RequestInProgressException;
import org.junit.jupiter.api.Test;
import org.springframework.util.backoff.FixedBackOff;

class InProgressBackOffTest {

    @Test
    void inProgressBackOff_whenCauseIsInProgress_thenRetriesWithoutLimit() {
        var backOff = KafkaAutoConfiguration.inProgressBackOff(new IllegalStateException(new RequestInProgressException("k")));

        assertThat(backOff).isInstanceOfSatisfying(FixedBackOff.class,
                fixed -> assertThat(fixed.getMaxAttempts()).isEqualTo(FixedBackOff.UNLIMITED_ATTEMPTS));
    }

    @Test
    void inProgressBackOff_whenAnotherFailure_thenKeepsTheDefault() {
        assertThat(KafkaAutoConfiguration.inProgressBackOff(new IllegalStateException("boom"))).isNull();
    }
}
