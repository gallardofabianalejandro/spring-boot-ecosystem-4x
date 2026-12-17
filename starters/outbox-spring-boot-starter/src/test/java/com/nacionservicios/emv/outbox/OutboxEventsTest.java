package com.nacionservicios.emv.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class OutboxEventsTest {

    record Placed(String orderId, String user) {
    }

    private static final EventSpec<Placed> SPEC = EventSpec.of("orders.placed.v1", "com.eshop.order.placed.v1", Placed::orderId);

    private final OutboxRecorder recorder = mock(OutboxRecorder.class);
    private final OutboxEvents events = new OutboxEvents(recorder, e -> "{\"json\":\"" + ((Placed) e).orderId() + "\"}");

    @Test
    void publish_whenEvent_thenRecordsItWithTheSpecDestinationTypeKeyAndSerializedPayload() {
        events.publish(SPEC, new Placed("o-1", "swn"));

        var captor = ArgumentCaptor.forClass(OutboxMessage.class);
        verify(recorder).record(captor.capture());
        var message = captor.getValue();
        assertThat(message.destination()).isEqualTo("orders.placed.v1");
        assertThat(message.type()).isEqualTo("com.eshop.order.placed.v1");
        assertThat(message.key()).isEqualTo("o-1");
        assertThat(message.payload()).isEqualTo("{\"json\":\"o-1\"}");
    }

    @Test
    void publish_whenSameEventTwice_thenTheEventIdIsTheSameSoConsumersCanDedupe() {
        events.publish(SPEC, new Placed("o-1", "swn"));
        events.publish(SPEC, new Placed("o-1", "swn"));
        events.publish(SPEC, new Placed("o-2", "swn"));

        var captor = ArgumentCaptor.forClass(OutboxMessage.class);
        verify(recorder, org.mockito.Mockito.times(3)).record(captor.capture());
        var ids = captor.getAllValues().stream().map(OutboxMessage::id).toList();
        assertThat(ids.get(0)).isEqualTo(ids.get(1)).isNotEqualTo(ids.get(2));
    }

    @Test
    void publish_whenSpecHasADiscriminator_thenSameKeyWithDifferentDiscriminatorGivesDifferentIds() {
        var spec = EventSpec.<Placed>of("t", "x.v1", Placed::orderId, Placed::user);

        events.publish(spec, new Placed("o-1", "v1"));
        events.publish(spec, new Placed("o-1", "v2"));
        events.publish(spec, new Placed("o-1", "v2"));

        var captor = ArgumentCaptor.forClass(OutboxMessage.class);
        verify(recorder, org.mockito.Mockito.times(3)).record(captor.capture());
        var ids = captor.getAllValues().stream().map(OutboxMessage::id).toList();
        assertThat(ids.get(0)).isNotEqualTo(ids.get(1));
        assertThat(ids.get(1)).isEqualTo(ids.get(2));
    }

    @Test
    void publish_whenSpecDefinesItsOwnEventId_thenUsesIt() {
        var fixed = UUID.randomUUID();
        var spec = new EventSpec<Placed>("t", "x.v1", Placed::orderId, p -> fixed);

        events.publish(spec, new Placed("o-1", "swn"));

        var captor = ArgumentCaptor.forClass(OutboxMessage.class);
        verify(recorder).record(captor.capture());
        assertThat(captor.getValue().id()).isEqualTo(fixed);
    }
}
