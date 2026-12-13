package ${package};

import static org.assertj.core.api.Assertions.assertThat;

import com.nacionservicios.emv.outbox.OutboxMessage;
import com.nacionservicios.emv.outbox.OutboxRecorder;
import com.nacionservicios.emv.testing.messaging.KafkaTestSupport;
import java.time.Duration;
import java.util.List;
import org.apache.kafka.clients.consumer.ConsumerRecord;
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

    @Test
    void record_whenTransactionCommits_thenCloudEventArrivesAndRollbackSendsNothing() {
        var committed = OutboxMessage.of(TOPIC, "k-ok", "smoke.ok.v1", "{\"ok\":true}");
        var rolledBack = OutboxMessage.of(TOPIC, "k-rb", "smoke.rb.v1", "{\"ok\":false}");
        tx.executeWithoutResult(s -> recorder.record(committed));
        tx.executeWithoutResult(s -> {
            recorder.record(rolledBack);
            s.setRollbackOnly();
        });

        List<ConsumerRecord<String, String>> seen;
        try (var consumer = KafkaTestSupport.consumerFor(kafka.getBootstrapServers(), TOPIC)) {
            seen = KafkaTestSupport.awaitRecords(consumer, 1, Duration.ofSeconds(45));
        }

        assertThat(seen).noneMatch(r -> "k-rb".equals(r.key()));
        var record = seen.get(0);
        assertThat(KafkaTestSupport.header(record, "ce_id")).isEqualTo(committed.id().toString());
        assertThat(record.key()).isEqualTo("k-ok");
        assertThat(KafkaTestSupport.header(record, "ce_type")).isEqualTo("smoke.ok.v1");
        assertThat(KafkaTestSupport.header(record, "ce_specversion")).isEqualTo("1.0");
    }
}
