package ${package};

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.awaitility.Awaitility.await;

import com.nacionservicios.emv.saga.SagaDefinition;
import com.nacionservicios.emv.saga.SagaLogEntry;
import com.nacionservicios.emv.saga.SagaOrchestrator;
import com.nacionservicios.emv.saga.SagaStatus;
import ${package}.domain.port.out.SampleItemRepository;
import ${package}.infrastructure.config.SampleItemSagaConfig;
import ${package}.infrastructure.config.SampleItemSagaConfig.Data;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;

/** La saga de ejemplo contra PostgreSQL real: camino feliz y compensacion del primer paso cuando falla el segundo. */
@SpringBootTest
@Import(TestcontainersConfig.class)
@ActiveProfiles("test")
@Sql("classpath:/cleanup-sample-item.sql")
class SampleItemSagaIntegrationTest {

    @Autowired SagaOrchestrator orchestrator;
    @Autowired SagaDefinition<Data> sampleItemOnboardingSaga;
    @Autowired SampleItemRepository repository;

    private SagaStatus awaitFinal(UUID id) {
        await().atMost(Duration.ofSeconds(30)).until(() -> {
            var status = orchestrator.find(id).orElseThrow().status();
            return status == SagaStatus.COMPLETED || status == SagaStatus.COMPENSATED || status == SagaStatus.FAILED;
        });
        return orchestrator.find(id).orElseThrow().status();
    }

    @Test
    void start_whenQuantityWithinLimit_thenCompletesAndKeepsTheItem() {
        var name = "saga-ok-" + UUID.randomUUID();
        var id = orchestrator.start(sampleItemOnboardingSaga, name, new Data(name, 5, BigDecimal.TEN, null));

        assertThat(awaitFinal(id)).isEqualTo(SagaStatus.COMPLETED);
        assertThat(repository.findByName(name)).isPresent();
        assertThat(orchestrator.history(id)).extracting(SagaLogEntry::step, SagaLogEntry::kind, SagaLogEntry::outcome)
                .containsExactly(tuple("create-item", "EXECUTE", "OK"),
                        tuple("check-quantity-limit", "EXECUTE", "OK"));
    }

    @Test
    void start_whenQuantityOverLimit_thenCompensatesAndRemovesTheItem() {
        var name = "saga-ko-" + UUID.randomUUID();
        var id = orchestrator.start(sampleItemOnboardingSaga, name,
                new Data(name, SampleItemSagaConfig.MAX_QUANTITY + 1, BigDecimal.TEN, null));

        assertThat(awaitFinal(id)).isEqualTo(SagaStatus.COMPENSATED);
        assertThat(repository.findByName(name)).isEmpty();
        assertThat(orchestrator.history(id)).extracting(SagaLogEntry::step, SagaLogEntry::kind, SagaLogEntry::outcome)
                .containsExactly(tuple("create-item", "EXECUTE", "OK"),
                        tuple("check-quantity-limit", "EXECUTE", "FAILED"),
                        tuple("create-item", "COMPENSATE", "OK"));
    }

    @Test
    void start_whenSameBusinessKeyTwice_thenReturnsTheSameSaga() {
        var name = "saga-idem-" + UUID.randomUUID();
        var data = new Data(name, 1, BigDecimal.ONE, null);

        var id = orchestrator.start(sampleItemOnboardingSaga, name, data);

        assertThat(orchestrator.start(sampleItemOnboardingSaga, name, data)).isEqualTo(id);
        // la saga corre en segundo plano sobre el contexto compartido: si no termina, ensucia los tests siguientes
        assertThat(awaitFinal(id)).isEqualTo(SagaStatus.COMPLETED);
    }
}
