package com.nacionservicios.emv.testing.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.MockConsumer;
import org.apache.kafka.common.TopicPartition;
import org.junit.jupiter.api.Test;

class KafkaTestSupportTest {

    private static MockConsumer<String, String> consumerWith(int records) {
        var consumer = new MockConsumer<String, String>("earliest");
        var tp = new TopicPartition("t", 0);
        consumer.assign(List.of(tp));
        consumer.updateBeginningOffsets(java.util.Map.of(tp, 0L));
        for (int i = 0; i < records; i++) {
            var record = new ConsumerRecord<>("t", 0, i, "k" + i, "v" + i);
            record.headers().add("ce_id", ("id-" + i).getBytes(StandardCharsets.UTF_8));
            consumer.addRecord(record);
        }
        return consumer;
    }

    @Test
    void awaitRecords_whenEnoughRecords_thenReturnsThem() {
        var records = KafkaTestSupport.awaitRecords(consumerWith(3), 3, Duration.ofSeconds(5));

        assertThat(records).hasSize(3);
        assertThat(KafkaTestSupport.header(records.get(1), "ce_id")).isEqualTo("id-1");
    }

    @Test
    void awaitRecords_whenFewerThanExpected_thenFailsAfterTheTimeout() {
        assertThatThrownBy(() -> KafkaTestSupport.awaitRecords(consumerWith(1), 2, Duration.ofMillis(400)))
                .isInstanceOf(AssertionError.class).hasMessageContaining("1 de 2");
    }

    @Test
    void header_whenMissing_thenNull() {
        var record = new ConsumerRecord<>("t", 0, 0L, "k", "v");

        assertThat(KafkaTestSupport.header(record, "ce_id")).isNull();
    }
}
