package com.nacionservicios.emv.vectorstore.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import com.nacionservicios.emv.vectorstore.NoopVectorStore;
import com.nacionservicios.emv.vectorstore.port.SearchHit;
import com.nacionservicios.emv.vectorstore.port.SemanticStore;
import com.nacionservicios.emv.vectorstore.port.StoredChunk;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.boot.SpringApplication;

class VectorStoreAutoConfigurationTest {

    private final ApplicationContextRunner runner =
            new ApplicationContextRunner().withConfiguration(AutoConfigurations.of(VectorStoreAutoConfiguration.class));

    static class MarkerStore implements SemanticStore {
        @Override
        public void upsert(List<StoredChunk> chunks) {}

        @Override
        public List<SearchHit> search(String query, int topK, double threshold) {
            return List.of();
        }

        @Override
        public void deleteBySource(String source) {}
    }

    @Test
    void context_whenVectorStorePresent_thenSemanticStoreRegistered() {
        runner.withBean(VectorStore.class, () -> new NoopVectorStore())
                .run(ctx -> assertThat(ctx).hasSingleBean(SemanticStore.class));
    }

    @Test
    void context_whenNoVectorStore_thenNoSemanticStore() {
        runner.run(ctx -> assertThat(ctx).doesNotHaveBean(SemanticStore.class));
    }

    @Test
    void context_whenDisabled_thenNoSemanticStore() {
        runner.withBean(VectorStore.class, () -> new NoopVectorStore())
                .withPropertyValues("app.infra.vectorstore.enabled=false")
                .run(ctx -> assertThat(ctx).doesNotHaveBean(SemanticStore.class));
    }

    @Test
    void context_whenCustomSemanticStore_thenRespected() {
        runner.withBean(VectorStore.class, () -> new NoopVectorStore())
                .withBean(SemanticStore.class, MarkerStore::new)
                .run(ctx -> assertThat(ctx.getBean(SemanticStore.class)).isInstanceOf(MarkerStore.class));
    }

    @Test
    void defaultsPostProcessor_whenNothingConfigured_thenAppliesFlywayAndPgvectorDefaults() {
        var env = new StandardEnvironment();
        new VectorStoreDefaultsEnvironmentPostProcessor().postProcessEnvironment(env, new SpringApplication());

        assertThat(env.getProperty("spring.ai.vectorstore.pgvector.initialize-schema")).isEqualTo("false");
        assertThat(env.getProperty("spring.ai.vectorstore.pgvector.index-type")).isEqualTo("HNSW");
        assertThat(env.getProperty("spring.ai.vectorstore.pgvector.distance-type")).isEqualTo("COSINE_DISTANCE");
        assertThat(env.getProperty("spring.ai.vectorstore.pgvector.dimensions")).isEqualTo("384");
        assertThat(env.getProperty("spring.flyway.placeholders.vectorDimensions")).isEqualTo("384");
        assertThat(env.getProperty("spring.flyway.locations")).contains("classpath:db/migration", "classpath:db/vectorstore");
    }

    @Test
    void defaultsPostProcessor_whenUserSetsDimensionsAndLocations_thenUserWins() {
        var env = new StandardEnvironment();
        env.getPropertySources().addFirst(new MapPropertySource("user", java.util.Map.of(
                "app.infra.vectorstore.dimensions", "768",
                "spring.flyway.locations", "classpath:custom")));
        new VectorStoreDefaultsEnvironmentPostProcessor().postProcessEnvironment(env, new SpringApplication());

        assertThat(env.getProperty("spring.ai.vectorstore.pgvector.dimensions")).isEqualTo("768");
        assertThat(env.getProperty("spring.flyway.placeholders.vectorDimensions")).isEqualTo("768");
        assertThat(env.getProperty("spring.flyway.locations")).isEqualTo("classpath:custom");
    }

    @Test
    void defaultsPostProcessor_whenDisabled_thenNoop() {
        var env = new StandardEnvironment();
        env.getPropertySources().addFirst(new MapPropertySource("user", java.util.Map.of("app.infra.vectorstore.enabled", "false")));
        new VectorStoreDefaultsEnvironmentPostProcessor().postProcessEnvironment(env, new SpringApplication());

        assertThat(env.getProperty("spring.ai.vectorstore.pgvector.index-type")).isNull();
    }
}
