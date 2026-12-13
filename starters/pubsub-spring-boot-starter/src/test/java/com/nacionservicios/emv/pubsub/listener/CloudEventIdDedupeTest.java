package com.nacionservicios.emv.pubsub.listener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.google.cloud.spring.pubsub.support.BasicAcknowledgeablePubsubMessage;
import com.google.protobuf.ByteString;
import com.google.pubsub.v1.ProjectSubscriptionName;
import com.google.pubsub.v1.PubsubMessage;
import com.nacionservicios.emv.core.idempotency.InMemoryIdempotencyStore;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;

/** Un reenvio del outbox cambia el messageId del broker pero conserva ce_id: no se debe procesar dos veces. */
class CloudEventIdDedupeTest {

    private static BasicAcknowledgeablePubsubMessage message(String messageId, String ceId) {
        var builder = PubsubMessage.newBuilder().setMessageId(messageId).setData(ByteString.copyFromUtf8("p"));
        if (ceId != null) {
            builder.putAttributes("ce_id", ceId);
        }
        var message = mock(BasicAcknowledgeablePubsubMessage.class);
        when(message.getPubsubMessage()).thenReturn(builder.build());
        when(message.getProjectSubscriptionName()).thenReturn(ProjectSubscriptionName.of("p", "s"));
        when(message.ack()).thenReturn(CompletableFuture.completedFuture(null));
        when(message.nack()).thenReturn(CompletableFuture.completedFuture(null));
        return message;
    }

    private static final class Listener extends AbstractIdempotentPubsubListener<String> {
        private final List<String> handled = new ArrayList<>();

        private Listener() {
            super(new InMemoryIdempotencyStore());
        }

        @Override
        protected Class<String> payloadType() {
            return String.class;
        }

        @Override
        protected void handle(String payload, BasicAcknowledgeablePubsubMessage message) {
            handled.add(payload);
        }
    }

    @Test
    void onMessage_whenSameCeIdWithDifferentMessageId_thenHandlesOnlyOnce() {
        var listener = new Listener();

        listener.onMessage(message("m-1", "evt-1"));
        listener.onMessage(message("m-2", "evt-1"));

        assertThat(listener.handled).hasSize(1);
    }

    @Test
    void onMessage_whenNoCeId_thenFallsBackToTheBrokerMessageId() {
        var listener = new Listener();

        listener.onMessage(message("m-1", null));
        listener.onMessage(message("m-2", null));

        assertThat(listener.handled).hasSize(2);
    }
}
