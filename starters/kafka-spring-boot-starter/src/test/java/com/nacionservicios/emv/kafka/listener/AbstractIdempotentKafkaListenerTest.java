package com.nacionservicios.emv.kafka.listener;

import com.nacionservicios.emv.core.AppConstants;
import com.nacionservicios.emv.core.idempotency.IdempotencyKeyGenerator;
import com.nacionservicios.emv.core.idempotency.IdempotencyStore;
import com.nacionservicios.emv.core.idempotency.RequestInProgressException;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.kafka.support.Acknowledgment;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AbstractIdempotentKafkaListenerTest {

    private static final String TOPIC = "pagos";
    private static final String BROKER_KEY = IdempotencyKeyGenerator.of(TOPIC, "0", "42");

    private final IdempotencyStore store = mock(IdempotencyStore.class);
    private final Acknowledgment acknowledgment = mock(Acknowledgment.class);

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    private ConsumerRecord<String, Object> record(Object value) {
        return new ConsumerRecord<>(TOPIC, 0, 42L, "k-1", value);
    }

    private void acquires(boolean acquired) {
        when(store.tryAcquire(anyString(), any(Duration.class))).thenReturn(acquired);
    }

    @Test
    void onMessage_whenFirstDelivery_thenHandlesMarksCompletedAndAcks() {
        acquires(true);
        TestListener listener = new TestListener(store);

        listener.onMessage(record("payload-1"), acknowledgment);

        assertThat(listener.handled).containsExactly("payload-1");
        verify(store).tryAcquire(BROKER_KEY, Duration.ofMinutes(10));
        verify(store).markCompleted(BROKER_KEY);
        verify(store, never()).release(anyString());
        verify(acknowledgment).acknowledge();
    }

    @Test
    void onMessage_whenDuplicate_thenSkipsHandleAndAcks() {
        acquires(false);
        when(store.statusOf(anyString())).thenReturn(Optional.of(IdempotencyStore.IdempotencyStatus.COMPLETED));
        TestListener listener = new TestListener(store);

        listener.onMessage(record("payload-1"), acknowledgment);

        assertThat(listener.handled).isEmpty();
        assertThat(listener.duplicates).isEqualTo(1);
        verify(store, never()).markCompleted(anyString());
        verify(store, never()).release(anyString());
        verify(acknowledgment).acknowledge();
    }

    @Test
    void onMessage_whenKeyIsInProgress_thenDoesNotAckSoItIsRedelivered() {
        acquires(false);
        when(store.statusOf(anyString())).thenReturn(Optional.of(IdempotencyStore.IdempotencyStatus.IN_PROGRESS));
        TestListener listener = new TestListener(store);

        assertThatThrownBy(() -> listener.onMessage(record("payload-1"), acknowledgment))
                .isInstanceOf(RequestInProgressException.class);

        assertThat(listener.handled).isEmpty();
        assertThat(listener.duplicates).isZero();
        verify(store, never()).release(anyString());
        verifyNoInteractions(acknowledgment);
    }

    @Test
    void onMessage_whenHandleFails_thenReleasesKeyRethrowsAndDoesNotAck() {
        acquires(true);
        TestListener listener = new TestListener(store);
        listener.failWith = new IllegalStateException("boom");

        assertThatThrownBy(() -> listener.onMessage(record("payload-1"), acknowledgment))
                .isSameAs(listener.failWith);

        verify(store).release(BROKER_KEY);
        verify(store, never()).markCompleted(anyString());
        verifyNoInteractions(acknowledgment);
        assertThat(listener.failures).isEqualTo(1);
    }

    @Test
    void onMessage_whenBusinessKeyOverridden_thenUsesDeterministicBusinessKey() {
        acquires(true);
        TestListener listener = new TestListener(store);
        listener.businessKey = "pago-987";

        listener.onMessage(record("payload-1"), acknowledgment);

        String expected = IdempotencyKeyGenerator.of("pago-987");
        verify(store).tryAcquire(expected, Duration.ofMinutes(10));
        verify(store).markCompleted(expected);
    }

    @Test
    void onMessage_whenCustomTtl_thenUsesThatTtl() {
        acquires(true);
        TestListener listener = new TestListener(store);
        listener.ttl = Duration.ofHours(2);

        listener.onMessage(record("payload-1"), acknowledgment);

        verify(store).tryAcquire(BROKER_KEY, Duration.ofHours(2));
    }

    @Test
    void onMessage_whenNoAcknowledgment_thenStillProcesses() {
        acquires(true);
        TestListener listener = new TestListener(store);

        listener.onMessage(record("payload-1"));

        assertThat(listener.handled).containsExactly("payload-1");
        verify(store).markCompleted(BROKER_KEY);
    }

    @Test
    void onMessage_whenPayloadTypeMismatch_thenFailsAndReleasesKey() {
        acquires(true);
        TestListener listener = new TestListener(store);

        assertThatThrownBy(() -> listener.onMessage(record(42), acknowledgment))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("java.lang.String");

        assertThat(listener.handled).isEmpty();
        verify(store).release(BROKER_KEY);
        verifyNoInteractions(acknowledgment);
    }

    @Test
    void onMessage_whenTombstone_thenHandlesNullPayload() {
        acquires(true);
        TestListener listener = new TestListener(store);

        listener.onMessage(record(null), acknowledgment);

        assertThat(listener.handled).containsExactly((String) null);
        verify(store).markCompleted(BROKER_KEY);
    }

    @Test
    void onMessage_whenProcessing_thenPopulatesMdcAndRestoresPreviousContext() {
        acquires(true);
        MDC.put("previa", "si");
        TestListener listener = new TestListener(store);

        listener.onMessage(record("payload-1"), acknowledgment);

        assertThat(listener.mdcDuringHandle)
                .containsEntry(AppConstants.Mdc.MESSAGING_SOURCE, TOPIC)
                .containsEntry(AppConstants.Mdc.MESSAGE_ID, "pagos-0-42")
                .containsEntry(AppConstants.Mdc.IDEMPOTENCY_KEY, BROKER_KEY)
                .containsEntry(AppConstants.Mdc.CORRELATION_ID, "pagos-0-42")
                .containsEntry("previa", "si");
        assertThat(MDC.getCopyOfContextMap()).containsOnlyKeys("previa");
    }

    @Test
    void onMessage_whenCorrelationHeaderPresent_thenReusesItSanitized() {
        acquires(true);
        TestListener listener = new TestListener(store);
        ConsumerRecord<String, Object> record = record("payload-1");
        record.headers().add(AppConstants.CORRELATION_ID_HEADER, "abc\n123".getBytes(StandardCharsets.UTF_8));

        listener.onMessage(record, acknowledgment);

        assertThat(listener.mdcDuringHandle).containsEntry(AppConstants.Mdc.CORRELATION_ID, "abc123");
    }

    private static final class TestListener extends AbstractIdempotentKafkaListener<String> {

        private final List<String> handled = new ArrayList<>();
        private Map<String, String> mdcDuringHandle;
        private RuntimeException failWith;
        private String businessKey;
        private Duration ttl = Duration.ofMinutes(10);
        private int duplicates;
        private int failures;

        private TestListener(IdempotencyStore store) {
            super(store);
        }

        @Override
        protected Class<String> payloadType() {
            return String.class;
        }

        @Override
        protected void handle(String payload, ConsumerRecord<?, ?> record) {
            this.mdcDuringHandle = MDC.getCopyOfContextMap();
            this.handled.add(payload);
            if (failWith != null) {
                throw failWith;
            }
        }

        @Override
        protected Optional<String> businessKey(ConsumerRecord<?, ?> record) {
            return Optional.ofNullable(businessKey);
        }

        @Override
        protected Duration idempotencyTtl() {
            return ttl;
        }

        @Override
        protected void onDuplicate(ConsumerRecord<?, ?> record) {
            duplicates++;
        }

        @Override
        protected void onFailure(ConsumerRecord<?, ?> record, RuntimeException exception) {
            failures++;
        }
    }
}
