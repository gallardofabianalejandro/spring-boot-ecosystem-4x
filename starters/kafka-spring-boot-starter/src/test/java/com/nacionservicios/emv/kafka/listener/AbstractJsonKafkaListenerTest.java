package com.nacionservicios.emv.kafka.listener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nacionservicios.emv.core.idempotency.InMemoryIdempotencyStore;
import java.util.ArrayList;
import java.util.List;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.support.converter.ConversionException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

class AbstractJsonKafkaListenerTest {

    record Placed(String orderId, int qty) {
    }

    private static final class Listener extends AbstractJsonKafkaListener<Placed> {
        private final List<Placed> handled = new ArrayList<>();

        private Listener() {
            super(new InMemoryIdempotencyStore(),
                    JsonMapper.builder().disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build());
        }

        @Override
        protected Class<Placed> payloadType() {
            return Placed.class;
        }

        @Override
        protected void handle(Placed payload, ConsumerRecord<?, ?> record) {
            handled.add(payload);
        }
    }

    private static ConsumerRecord<String, String> record(String json) {
        return new ConsumerRecord<>("t", 0, 1L, "k", json);
    }

    @Test
    void onMessage_whenJsonString_thenDeserializesToThePayloadTypeIgnoringUnknownFields() {
        var listener = new Listener();

        listener.onMessage(record("{\"orderId\":\"o-1\",\"qty\":2,\"extra\":true}"));

        assertThat(listener.handled).containsExactly(new Placed("o-1", 2));
    }

    @Test
    void onMessage_whenInvalidJson_thenFailsWithAConversionExceptionThatIsNotRetried() {
        var listener = new Listener();

        assertThatThrownBy(() -> listener.onMessage(record("no es json"))).isInstanceOf(ConversionException.class);
        assertThat(listener.handled).isEmpty();
    }
}
