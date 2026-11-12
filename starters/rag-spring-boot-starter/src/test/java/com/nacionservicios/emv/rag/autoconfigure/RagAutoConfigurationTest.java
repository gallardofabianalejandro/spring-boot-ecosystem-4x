package com.nacionservicios.emv.rag.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import com.nacionservicios.emv.ai.gateway.AiGateway;
import com.nacionservicios.emv.rag.Fakes;
import com.nacionservicios.emv.rag.ingest.IngestionService;
import com.nacionservicios.emv.rag.ingest.IngestionStateStore;
import com.nacionservicios.emv.rag.query.RagService;
import com.nacionservicios.emv.vectorstore.port.SemanticStore;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class RagAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(RagAutoConfiguration.class))
            .withBean(SemanticStore.class, Fakes.InMemoryStore::new)
            .withBean(AiGateway.class, Fakes.RecordingGateway::new)
            .withBean(IngestionStateStore.class, Fakes.InMemoryState::new);

    @Test
    void context_whenDependenciesPresent_thenServicesRegistered() {
        runner.run(ctx -> {
            assertThat(ctx).hasSingleBean(IngestionService.class);
            assertThat(ctx).hasSingleBean(RagService.class);
        });
    }

    @Test
    void context_whenDisabled_thenNothingRegistered() {
        runner.withPropertyValues("app.infra.rag.enabled=false").run(ctx -> {
            assertThat(ctx).doesNotHaveBean(IngestionService.class);
            assertThat(ctx).doesNotHaveBean(RagService.class);
        });
    }

    @Test
    void context_whenNoSemanticStore_thenNothingRegistered() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(RagAutoConfiguration.class))
                .withBean(AiGateway.class, Fakes.RecordingGateway::new)
                .run(ctx -> assertThat(ctx).doesNotHaveBean(RagService.class));
    }

    @Test
    void properties_whenDefaults_thenSaneValues() {
        runner.run(ctx -> {
            var p = ctx.getBean(RagPlatformProperties.class);
            assertThat(p.topK()).isEqualTo(4);
            assertThat(p.similarityThreshold()).isEqualTo(0.6);
            assertThat(p.chunkSize()).isEqualTo(800);
            assertThat(p.chunkOverlap()).isEqualTo(100);
        });
    }
}
