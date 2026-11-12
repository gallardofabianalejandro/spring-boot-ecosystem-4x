package com.nacionservicios.emv.vectorstore;

import static org.assertj.core.api.Assertions.assertThat;

import com.nacionservicios.emv.vectorstore.port.SearchHit;
import com.nacionservicios.emv.vectorstore.port.SemanticStore;
import com.nacionservicios.emv.vectorstore.port.StoredChunk;
import java.util.List;
import java.util.Map;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import com.nacionservicios.emv.vectorstore.autoconfigure.SpringAiSemanticStore;

/** Postgres + pgvector reales: valida el script Flyway del starter y el puerto SemanticStore. */
@Testcontainers
class PgVectorSemanticStoreTest {

    @Container
    static PostgreSQLContainer<?> pg = new PostgreSQLContainer<>(
            DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres"));

    static JdbcTemplate jdbc;
    static SemanticStore store;

    @BeforeAll
    static void setUp() {
        var ds = new DriverManagerDataSource(pg.getJdbcUrl(), pg.getUsername(), pg.getPassword());
        Flyway.configure()
                .dataSource(ds)
                .locations("classpath:db/vectorstore")
                .placeholders(Map.of("vectorDimensions", String.valueOf(HashingEmbeddingModel.DIMENSIONS)))
                .load()
                .migrate();
        jdbc = new JdbcTemplate(ds);
        var vectorStore = PgVectorStore.builder(jdbc, new HashingEmbeddingModel())
                .dimensions(HashingEmbeddingModel.DIMENSIONS)
                .initializeSchema(false)
                .build();
        store = new SpringAiSemanticStore(vectorStore);
    }

    @BeforeEach
    void clean() {
        jdbc.execute("DELETE FROM vector_store");
    }

    private long rows() {
        return jdbc.queryForObject("SELECT count(*) FROM vector_store", Long.class);
    }

    @Test
    void flywayScript_whenRerun_thenIdempotent() {
        var ds = new DriverManagerDataSource(pg.getJdbcUrl(), pg.getUsername(), pg.getPassword());
        Flyway.configure()
                .dataSource(ds)
                .locations("classpath:db/vectorstore")
                .placeholders(Map.of("vectorDimensions", "384"))
                .load()
                .migrate();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM information_schema.tables WHERE table_name='vector_store'", Long.class))
                .isEqualTo(1);
    }

    @Test
    void upsert_whenSameIdsTwice_thenNoDuplicates() {
        var chunks = List.of(
                new StoredChunk("11111111-1111-1111-1111-111111111111", "cierre de conciliacion a las tres", Map.of("source", "a")),
                new StoredChunk("22222222-2222-2222-2222-222222222222", "receta de harina y huevos", Map.of("source", "a")));
        store.upsert(chunks);
        store.upsert(chunks);

        assertThat(rows()).isEqualTo(2);
    }

    @Test
    void search_whenQuery_thenMostSimilarFirstAndThresholdApplied() {
        store.upsert(List.of(
                new StoredChunk("11111111-1111-1111-1111-111111111111", "cierre de conciliacion a las tres", Map.of("source", "a")),
                new StoredChunk("22222222-2222-2222-2222-222222222222", "receta de harina y huevos", Map.of("source", "b"))));

        List<SearchHit> hits = store.search("cuando corre el cierre de conciliacion", 2, 0.3);

        assertThat(hits).isNotEmpty();
        assertThat(hits.getFirst().content()).contains("conciliacion");
        assertThat(hits).noneMatch(h -> h.content().contains("harina"));
    }

    @Test
    void deleteBySource_whenCalled_thenOnlyThatSourceRemoved() {
        store.upsert(List.of(
                new StoredChunk("11111111-1111-1111-1111-111111111111", "uno", Map.of("source", "a")),
                new StoredChunk("22222222-2222-2222-2222-222222222222", "dos", Map.of("source", "b"))));

        store.deleteBySource("a");

        assertThat(rows()).isEqualTo(1);
        assertThat(store.search("dos", 5, 0.0)).extracting(SearchHit::content).containsExactly("dos");
    }
}
