package com.nacionservicios.emv.pubsub.deadletter;

import com.google.cloud.spring.pubsub.core.publisher.PubSubPublisherOperations;
import com.google.cloud.spring.pubsub.support.BasicAcknowledgeablePubsubMessage;
import com.google.protobuf.ByteString;
import com.google.pubsub.v1.ProjectSubscriptionName;
import com.google.pubsub.v1.PubsubMessage;
import com.nacionservicios.emv.pubsub.autoconfigure.PubsubPlatformProperties;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PubsubDeadLetterPublisherTest {

    private static final String DELIVERY_ATTEMPT_ATTRIBUTE = "googclient_deliveryattempt";

    private final PubSubPublisherOperations publisher = mock(PubSubPublisherOperations.class);

    private PubsubDeadLetterPublisher publisherWith(PubsubPlatformProperties.DeadLetter config) {
        when(publisher.publish(anyString(), any(PubsubMessage.class)))
                .thenReturn(CompletableFuture.completedFuture("dlq-message-id"));
        return new PubsubDeadLetterPublisher(publisher, config);
    }

    private PubsubPlatformProperties.DeadLetter defaults() {
        return new PubsubPlatformProperties.DeadLetter(true, "-dlq", 5, null);
    }

    @Test
    void deadLetterTopicFor_whenNoExplicitTopic_thenAppendsSuffix() {
        assertThat(publisherWith(defaults()).deadLetterTopicFor("pagos-sub")).isEqualTo("pagos-sub-dlq");
    }

    @Test
    void deadLetterTopicFor_whenExplicitTopic_thenOverridesSuffix() {
        PubsubPlatformProperties.DeadLetter config = new PubsubPlatformProperties.DeadLetter(true, "-dlq", 5, "descartes");
        assertThat(publisherWith(config).deadLetterTopicFor("pagos-sub")).isEqualTo("descartes");
    }

    @Test
    void deadLetterTopicFor_whenBlankSourceAndNoTopic_thenFails() {
        PubsubDeadLetterPublisher deadLetterPublisher = publisherWith(defaults());
        assertThatThrownBy(() -> deadLetterPublisher.deadLetterTopicFor(" "))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void deliveryAttempt_whenNoBrokerCounter_thenEmpty() {
        PubsubMessage message = PubsubMessage.newBuilder().setMessageId("m-1").build();
        assertThat(publisherWith(defaults()).deliveryAttempt(message)).isEmpty();
    }

    @Test
    void deliveryAttempt_whenBrokerCounterPresent_thenReadsIt() {
        PubsubMessage message = PubsubMessage.newBuilder()
                .setMessageId("m-1")
                .putAttributes(DELIVERY_ATTEMPT_ATTRIBUTE, "3")
                .build();
        assertThat(publisherWith(defaults()).deliveryAttempt(message)).contains(3);
    }

    @Test
    void exhausted_whenAttemptsBelowLimit_thenFalse() {
        PubsubMessage message = PubsubMessage.newBuilder()
                .setMessageId("m-1")
                .putAttributes(DELIVERY_ATTEMPT_ATTRIBUTE, "4")
                .build();
        assertThat(publisherWith(defaults()).exhausted(message)).isFalse();
    }

    @Test
    void exhausted_whenAttemptsReachLimit_thenTrue() {
        PubsubMessage message = PubsubMessage.newBuilder()
                .setMessageId("m-1")
                .putAttributes(DELIVERY_ATTEMPT_ATTRIBUTE, "5")
                .build();
        assertThat(publisherWith(defaults()).exhausted(message)).isTrue();
    }

    @Test
    void exhausted_whenNoCounter_thenFalse() {
        PubsubMessage message = PubsubMessage.newBuilder().setMessageId("m-1").build();
        assertThat(publisherWith(defaults()).exhausted(message)).isFalse();
    }

    @Test
    void publish_whenCalled_thenCopiesPayloadAndAddsDiagnostics() {
        PubsubDeadLetterPublisher deadLetterPublisher = publisherWith(defaults());
        PubsubMessage original = PubsubMessage.newBuilder()
                .setMessageId("m-42")
                .setData(ByteString.copyFromUtf8("{\"id\":1}"))
                .putAttributes("tenant", "emv")
                .putAttributes(DELIVERY_ATTEMPT_ATTRIBUTE, "6")
                .build();

        CompletableFuture<String> result =
                deadLetterPublisher.publish("pagos-sub", original, new IllegalStateException("payload invalido"));

        assertThat(result.join()).isEqualTo("dlq-message-id");

        ArgumentCaptor<String> topic = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<PubsubMessage> sent = ArgumentCaptor.forClass(PubsubMessage.class);
        verify(publisher).publish(topic.capture(), sent.capture());

        assertThat(topic.getValue()).isEqualTo("pagos-sub-dlq");
        assertThat(sent.getValue().getData().toStringUtf8()).isEqualTo("{\"id\":1}");
        assertThat(sent.getValue().getAttributesMap())
                .containsEntry("tenant", "emv")
                .containsEntry(PubsubDeadLetterPublisher.ATTR_ORIGINAL_SOURCE, "pagos-sub")
                .containsEntry(PubsubDeadLetterPublisher.ATTR_ORIGINAL_MESSAGE_ID, "m-42")
                .containsEntry(PubsubDeadLetterPublisher.ATTR_DELIVERY_ATTEMPT, "6")
                .containsEntry(PubsubDeadLetterPublisher.ATTR_EXCEPTION_CLASS, IllegalStateException.class.getName())
                .containsEntry(PubsubDeadLetterPublisher.ATTR_EXCEPTION_MESSAGE, "payload invalido");
    }

    @Test
    void publish_whenOriginalHasReservedAttributes_thenDoesNotCopyThem() {
        PubsubDeadLetterPublisher deadLetterPublisher = publisherWith(defaults());
        PubsubMessage original = PubsubMessage.newBuilder()
                .setMessageId("m-42")
                .putAttributes(DELIVERY_ATTEMPT_ATTRIBUTE, "6")
                .build();

        deadLetterPublisher.publish("pagos-sub", original, null);

        ArgumentCaptor<PubsubMessage> sent = ArgumentCaptor.forClass(PubsubMessage.class);
        verify(publisher).publish(anyString(), sent.capture());
        assertThat(sent.getValue().getAttributesMap()).doesNotContainKey(DELIVERY_ATTEMPT_ATTRIBUTE);
    }

    @Test
    void publish_whenAcknowledgeableMessage_thenDerivesTopicFromSubscription() {
        PubsubDeadLetterPublisher deadLetterPublisher = publisherWith(defaults());
        PubsubMessage original = PubsubMessage.newBuilder().setMessageId("m-7").build();
        BasicAcknowledgeablePubsubMessage message = mock(BasicAcknowledgeablePubsubMessage.class);
        when(message.getProjectSubscriptionName())
                .thenReturn(ProjectSubscriptionName.of("emv-dev", "pagos-sub"));
        when(message.getPubsubMessage()).thenReturn(original);

        deadLetterPublisher.publish(message, new RuntimeException("boom"));

        ArgumentCaptor<String> topic = ArgumentCaptor.forClass(String.class);
        verify(publisher).publish(topic.capture(), any(PubsubMessage.class));
        assertThat(topic.getValue()).isEqualTo("pagos-sub-dlq");
    }
}
