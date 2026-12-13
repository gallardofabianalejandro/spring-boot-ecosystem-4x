package ${package};

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.nacionservicios.emv.outbox.OutboxMessage;
import com.nacionservicios.emv.outbox.OutboxRecorder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.kafka.KafkaContainer;

/** El mensaje guardado en una transaccion llega a Kafka como CloudEvent; con rollback no sale nada. */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfig.class)
class OutboxKafkaIntegrationTest {

    private static final String TOPIC = "outbox.smoke.v1";

    @Autowired OutboxRecorder recorder;
    @Autowired TransactionTemplate tx;
    @Autowired KafkaContainer kafka;

    private KafkaConsumer<String, String> consumer() {
        var consumer = new KafkaConsumer<String, String>(Map.<String, Object>of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "smoke-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class));
        consumer.subscribe(List.of(TOPIC));
        return consumer;
    }

    private static String header(ConsumerRecord<String, String> record, String name) {
        var h = record.headers().lastHeader(name);
        return h == null ? null : new String(h.value(), StandardCharsets.UTF_8);
    }

    @Test
    void record_whenTransactionCommits_thenCloudEventArrivesAndRollbackSendsNothing() {
        var committed = OutboxMessage.of(TOPIC, "k-ok", "smoke.ok.v1", "{\"ok\":true}");
        var rolledBack = OutboxMessage.of(TOPIC, "k-rb", "smoke.rb.v1", "{\"ok\":false}");
        tx.executeWithoutResult(s -> recorder.record(committed));
        tx.executeWithoutResult(s -> {
            recorder.record(rolledBack);
            s.setRollbackOnly();
        });

        var seen = new ArrayList<ConsumerRecord<String, String>>();
        try (var consumer = consumer()) {
            await().atMost(Duration.ofSeconds(45)).until(() -> {
                consumer.poll(Duration.ofMillis(300)).forEach(seen::add);
                return seen.stream().anyMatch(r -> committed.id().toString().equals(header(r, "ce_id")));
            });
        }

        assertThat(seen).noneMatch(r -> "k-rb".equals(r.key()));
        var record = seen.stream().filter(r -> committed.id().toString().equals(header(r, "ce_id"))).findFirst().orElseThrow();
        assertThat(record.key()).isEqualTo("k-ok");
        assertThat(header(record, "ce_type")).isEqualTo("smoke.ok.v1");
        assertThat(header(record, "ce_specversion")).isEqualTo("1.0");
    }
}
