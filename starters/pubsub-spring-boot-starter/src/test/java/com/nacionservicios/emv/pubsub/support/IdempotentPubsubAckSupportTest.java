package com.nacionservicios.emv.pubsub.support;

import com.google.cloud.spring.pubsub.support.BasicAcknowledgeablePubsubMessage;
import com.google.pubsub.v1.PubsubMessage;
import com.nacionservicios.emv.core.idempotency.IdempotencyKeyGenerator;
import com.nacionservicios.emv.core.idempotency.IdempotencyStore;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class IdempotentPubsubAckSupportTest {

    private final IdempotencyStore store = mock(IdempotencyStore.class);
    private final IdempotentPubsubAckSupport support = new IdempotentPubsubAckSupport();

    private BasicAcknowledgeablePubsubMessage messageWithId(String messageId) {
        BasicAcknowledgeablePubsubMessage message = mock(BasicAcknowledgeablePubsubMessage.class);
        when(message.getPubsubMessage()).thenReturn(PubsubMessage.newBuilder().setMessageId(messageId).build());
        return message;
    }

    @Test
    void keyOf_whenSameMessageId_thenDeterministicKey() {
        String expected = IdempotencyKeyGenerator.of("m-1");
        assertThat(support.keyOf("m-1")).isEqualTo(expected);
        assertThat(support.keyOf(messageWithId("m-1"))).isEqualTo(expected);
        assertThat(IdempotentPubsubAckSupport.keyFor("m-1")).isEqualTo(expected);
    }

    @Test
    void shouldProcess_whenKeyAvailable_thenTrue() {
        when(store.tryAcquire(eq(IdempotencyKeyGenerator.of("m-1")), any(Duration.class))).thenReturn(true);
        assertThat(support.shouldProcess(store, messageWithId("m-1"))).isTrue();
    }

    @Test
    void shouldProcess_whenKeyAlreadyTaken_thenFalse() {
        when(store.tryAcquire(eq(IdempotencyKeyGenerator.of("m-1")), any(Duration.class))).thenReturn(false);
        assertThat(support.shouldProcess(store, "m-1")).isFalse();
    }

    @Test
    void shouldProcess_whenCustomTtl_thenUsesThatTtl() {
        Duration ttl = Duration.ofMinutes(30);
        when(store.tryAcquire(IdempotencyKeyGenerator.of("m-1"), ttl)).thenReturn(true);

        assertThat(support.shouldProcess(store, messageWithId("m-1"), ttl)).isTrue();
        verify(store).tryAcquire(IdempotencyKeyGenerator.of("m-1"), ttl);
    }

    @Test
    void shouldProcess_whenBlankMessageId_thenFails() {
        assertThatThrownBy(() -> support.shouldProcess(store, " "))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void staticApi_whenUsed_thenStillDelegatesToStore() {
        when(store.tryAcquire(eq(IdempotencyKeyGenerator.of("m-9")), any(Duration.class))).thenReturn(true);

        assertThat(IdempotentPubsubAckSupport.tryProcess("m-9", store)).isTrue();
        IdempotentPubsubAckSupport.markCompleted("m-9", store);

        verify(store).markCompleted(IdempotencyKeyGenerator.of("m-9"));
    }
}
