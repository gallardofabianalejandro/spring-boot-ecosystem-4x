package com.nacionservicios.emv.kafka.idempotency;

import com.nacionservicios.emv.core.idempotency.IdempotencyKeyGenerator;
import com.nacionservicios.emv.core.idempotency.IdempotencyStore;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class IdempotentKafkaListenerSupportTest {

    private final IdempotencyStore store = mock(IdempotencyStore.class);
    private final IdempotentKafkaListenerSupport support = new IdempotentKafkaListenerSupport();

    private ConsumerRecord<String, String> record() {
        return new ConsumerRecord<>("pagos", 0, 42L, "k-1", "v-1");
    }

    @Test
    void keyOf_whenSameCoordinates_thenDeterministicKey() {
        assertThat(support.keyOf(record()))
                .isEqualTo(IdempotencyKeyGenerator.of("pagos", "0", "42"))
                .isEqualTo(support.keyOf(record()));
    }

    @Test
    void keyOf_whenBusinessKey_thenDeterministicKey() {
        assertThat(support.keyOf("pago-987")).isEqualTo(IdempotencyKeyGenerator.of("pago-987"));
    }

    @Test
    void keyOf_whenBlankBusinessKey_thenFails() {
        assertThatThrownBy(() -> support.keyOf(" ")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldProcess_whenKeyAvailable_thenTrue() {
        when(store.tryAcquire(eq(support.keyOf(record())), any(Duration.class))).thenReturn(true);
        assertThat(support.shouldProcess(store, record())).isTrue();
    }

    @Test
    void shouldProcess_whenKeyAlreadyTaken_thenFalse() {
        when(store.tryAcquire(eq(support.keyOf("pago-987")), any(Duration.class))).thenReturn(false);
        assertThat(support.shouldProcess(store, "pago-987")).isFalse();
    }

    @Test
    void shouldProcess_whenCustomTtl_thenUsesThatTtl() {
        Duration ttl = Duration.ofMinutes(30);
        when(store.tryAcquire(support.keyOf("pago-987"), ttl)).thenReturn(true);

        assertThat(support.shouldProcess(store, "pago-987", ttl)).isTrue();
        verify(store).tryAcquire(support.keyOf("pago-987"), ttl);
    }
}
