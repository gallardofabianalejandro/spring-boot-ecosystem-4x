package com.nacionservicios.emv.pubsub.listener;

import com.google.cloud.spring.pubsub.support.BasicAcknowledgeablePubsubMessage;
import com.google.protobuf.ByteString;
import com.google.pubsub.v1.ProjectSubscriptionName;
import com.google.pubsub.v1.PubsubMessage;
import com.nacionservicios.emv.core.AppConstants;
import com.nacionservicios.emv.core.idempotency.IdempotencyKeyGenerator;
import com.nacionservicios.emv.core.idempotency.IdempotencyStore;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AbstractIdempotentPubsubListenerTest {

    private static final String SUBSCRIPTION = "pagos-sub";
    private static final String MESSAGE_ID = "m-42";
    private static final String BROKER_KEY = IdempotencyKeyGenerator.of(MESSAGE_ID);

    private final IdempotencyStore store = mock(IdempotencyStore.class);

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    private BasicAcknowledgeablePubsubMessage message(String payload, Map<String, String> attributes) {
        PubsubMessage.Builder builder = PubsubMessage.newBuilder().setMessageId(MESSAGE_ID);
        if (payload != null) {
            builder.setData(ByteString.copyFromUtf8(payload));
        }
        attributes.forEach(builder::putAttributes);

        BasicAcknowledgeablePubsubMessage message = mock(BasicAcknowledgeablePubsubMessage.class);
        when(message.getPubsubMessage()).thenReturn(builder.build());
        when(message.getProjectSubscriptionName())
                .thenReturn(ProjectSubscriptionName.of("emv-dev", SUBSCRIPTION));
        when(message.ack()).thenReturn(CompletableFuture.completedFuture(null));
        when(message.nack()).thenReturn(CompletableFuture.completedFuture(null));
        return message;
    }

    private BasicAcknowledgeablePubsubMessage message(String payload) {
        return message(payload, Map.of());
    }

    private void acquires(boolean acquired) {
        when(store.tryAcquire(anyString(), any(Duration.class))).thenReturn(acquired);
    }

    @Test
    void onMessage_whenFirstDelivery_thenHandlesMarksCompletedAndAcks() {
        acquires(true);
        TestListener listener = new TestListener(store);
        BasicAcknowledgeablePubsubMessage message = message("payload-1");

        listener.onMessage(message);

        assertThat(listener.handled).containsExactly("payload-1");
        verify(store).tryAcquire(BROKER_KEY, Duration.ofMinutes(10));
        verify(store).markCompleted(BROKER_KEY);
        verify(store, never()).release(anyString());
        verify(message).ack();
        verify(message, never()).nack();
    }

    @Test
    void onMessage_whenDuplicate_thenSkipsHandleAndAcks() {
        acquires(false);
        when(store.statusOf(anyString())).thenReturn(Optional.of(IdempotencyStore.IdempotencyStatus.COMPLETED));
        TestListener listener = new TestListener(store);
        BasicAcknowledgeablePubsubMessage message = message("payload-1");

        listener.onMessage(message);

        assertThat(listener.handled).isEmpty();
        assertThat(listener.duplicates).isEqualTo(1);
        verify(store, never()).markCompleted(anyString());
        verify(message).ack();
    }

    @Test
    void onMessage_whenKeyIsInProgress_thenNacksSoItIsRedelivered() {
        acquires(false);
        when(store.statusOf(anyString())).thenReturn(Optional.of(IdempotencyStore.IdempotencyStatus.IN_PROGRESS));
        TestListener listener = new TestListener(store);
        BasicAcknowledgeablePubsubMessage message = message("payload-1");

        listener.onMessage(message);

        assertThat(listener.handled).isEmpty();
        assertThat(listener.duplicates).isZero();
        verify(store, never()).release(anyString());
        verify(message).nack();
        verify(message, never()).ack();
    }

    @Test
    void onMessage_whenHandleFails_thenReleasesKeyNacksAndRethrows() {
        acquires(true);
        TestListener listener = new TestListener(store);
        listener.failWith = new IllegalStateException("boom");
        BasicAcknowledgeablePubsubMessage message = message("payload-1");

        assertThatThrownBy(() -> listener.onMessage(message)).isSameAs(listener.failWith);

        verify(store).release(BROKER_KEY);
        verify(store, never()).markCompleted(anyString());
        verify(message).nack();
        verify(message, never()).ack();
        assertThat(listener.failures).isEqualTo(1);
    }

    @Test
    void onMessage_whenBusinessKeyOverridden_thenUsesDeterministicBusinessKey() {
        acquires(true);
        TestListener listener = new TestListener(store);
        listener.businessKey = "pago-987";

        listener.onMessage(message("payload-1"));

        String expected = IdempotencyKeyGenerator.of("pago-987");
        verify(store).tryAcquire(expected, Duration.ofMinutes(10));
        verify(store).markCompleted(expected);
    }

    @Test
    void onMessage_whenCustomTtl_thenUsesThatTtl() {
        acquires(true);
        TestListener listener = new TestListener(store);
        listener.ttl = Duration.ofHours(2);

        listener.onMessage(message("payload-1"));

        verify(store).tryAcquire(BROKER_KEY, Duration.ofHours(2));
    }

    @Test
    void accept_whenUsedAsConsumer_thenDelegatesToTemplate() {
        acquires(true);
        TestListener listener = new TestListener(store);

        listener.accept(message("payload-1"));

        assertThat(listener.handled).containsExactly("payload-1");
    }

    @Test
    void onMessage_whenPayloadNotConvertible_thenFailsAndReleasesKey() {
        acquires(true);
        UnsupportedTypeListener listener = new UnsupportedTypeListener(store);
        BasicAcknowledgeablePubsubMessage message = message("payload-1");

        assertThatThrownBy(() -> listener.onMessage(message)).isInstanceOf(RuntimeException.class);

        verify(store).release(BROKER_KEY);
        verify(message).nack();
    }

    @Test
    void onMessage_whenProcessing_thenPopulatesMdcAndRestoresPreviousContext() {
        acquires(true);
        MDC.put("previa", "si");
        TestListener listener = new TestListener(store);

        listener.onMessage(message("payload-1"));

        assertThat(listener.mdcDuringHandle)
                .containsEntry(AppConstants.Mdc.MESSAGING_SOURCE, SUBSCRIPTION)
                .containsEntry(AppConstants.Mdc.MESSAGE_ID, MESSAGE_ID)
                .containsEntry(AppConstants.Mdc.IDEMPOTENCY_KEY, BROKER_KEY)
                .containsEntry(AppConstants.Mdc.CORRELATION_ID, MESSAGE_ID)
                .containsEntry("previa", "si");
        assertThat(MDC.getCopyOfContextMap()).containsOnlyKeys("previa");
    }

    @Test
    void onMessage_whenCorrelationAttributePresent_thenReusesItSanitized() {
        acquires(true);
        TestListener listener = new TestListener(store);

        listener.onMessage(message("payload-1", Map.of(AppConstants.CORRELATION_ID_HEADER, "abc\n123")));

        assertThat(listener.mdcDuringHandle).containsEntry(AppConstants.Mdc.CORRELATION_ID, "abc123");
    }

    private static final class TestListener extends AbstractIdempotentPubsubListener<String> {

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
        protected void handle(String payload, BasicAcknowledgeablePubsubMessage message) {
            this.mdcDuringHandle = MDC.getCopyOfContextMap();
            this.handled.add(payload);
            if (failWith != null) {
                throw failWith;
            }
        }

        @Override
        protected Optional<String> businessKey(BasicAcknowledgeablePubsubMessage message) {
            return Optional.ofNullable(businessKey);
        }

        @Override
        protected Duration idempotencyTtl() {
            return ttl;
        }

        @Override
        protected void onDuplicate(BasicAcknowledgeablePubsubMessage message) {
            duplicates++;
        }

        @Override
        protected void onFailure(BasicAcknowledgeablePubsubMessage message, RuntimeException exception) {
            failures++;
        }
    }

    /** El converter simple de Spring Cloud GCP solo sabe String / byte[] / ByteString. */
    private static final class UnsupportedTypeListener extends AbstractIdempotentPubsubListener<Integer> {

        private UnsupportedTypeListener(IdempotencyStore store) {
            super(store);
        }

        @Override
        protected Class<Integer> payloadType() {
            return Integer.class;
        }

        @Override
        protected void handle(Integer payload, BasicAcknowledgeablePubsubMessage message) {
            throw new AssertionError("no debería llegar acá");
        }
    }
}
