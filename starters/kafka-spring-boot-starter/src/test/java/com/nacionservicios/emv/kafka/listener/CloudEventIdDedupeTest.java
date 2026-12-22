package com.nacionservicios.emv.kafka.listener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.nacionservicios.emv.core.idempotency.IdempotencyKeyGenerator;
import com.nacionservicios.emv.core.idempotency.IdempotencyStore;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;

class CloudEventIdDedupeTest {

    private final IdempotencyStore store = mock(IdempotencyStore.class);

    private static ConsumerRecord<String, Object> record(long offset, String ceId) {
        var record = new ConsumerRecord<String, Object>("orders", 0, offset, "k", "payload");
        if (ceId != null) {
            record.headers().add("ce_id", ceId.getBytes(StandardCharsets.UTF_8));
        }
        return record;
    }

    @Test
    void onMessage_whenCloudEventIdHeaderPresent_thenKeyIsTheEventIdNotTheOffset() {
        when(store.tryAcquire(anyString(), any(Duration.class))).thenReturn(true);
        var listener = new Listener(store);

        listener.onMessage(record(7L, "evt-123"));

        verify(store).tryAcquire(IdempotencyKeyGenerator.of("evt-123"), Duration.ofMinutes(10));
        assertThat(listener.handled).containsExactly("payload");
    }

    @Test
    void onMessage_whenSameEventRepublishedAtAnotherOffset_thenSecondDeliveryIsADuplicate() {
        when(store.tryAcquire(anyString(), any(Duration.class))).thenReturn(true, false);
        when(store.statusOf(anyString())).thenReturn(java.util.Optional.of(IdempotencyStore.IdempotencyStatus.COMPLETED));
        var listener = new Listener(store);

        listener.onMessage(record(7L, "evt-123"));
        listener.onMessage(record(91L, "evt-123"));

        assertThat(listener.handled).hasSize(1);
        assertThat(listener.duplicates).isEqualTo(1);
    }

    @Test
    void onMessage_whenNoCloudEventId_thenFallsBackToBrokerCoordinates() {
        when(store.tryAcquire(anyString(), any(Duration.class))).thenReturn(true);

        new Listener(store).onMessage(record(7L, null));

        verify(store).tryAcquire(IdempotencyKeyGenerator.of("orders", "0", "7"), Duration.ofMinutes(10));
    }

    private static final class Listener extends AbstractIdempotentKafkaListener<String> {
        private final List<String> handled = new ArrayList<>();
        private int duplicates;

        private Listener(IdempotencyStore store) {
            super(store);
        }

        @Override
        protected Class<String> payloadType() {
            return String.class;
        }

        @Override
        protected void handle(String payload, ConsumerRecord<?, ?> record) {
            handled.add(payload);
        }

        @Override
        protected void onDuplicate(ConsumerRecord<?, ?> record) {
            duplicates++;
        }
    }
}
