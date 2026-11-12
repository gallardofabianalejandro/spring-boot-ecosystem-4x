package com.nacionservicios.emv.vectorstore;

import static org.assertj.core.api.Assertions.assertThat;

import com.nacionservicios.emv.vectorstore.autoconfigure.SpringAiSemanticStore;
import com.nacionservicios.emv.vectorstore.port.SemanticStore;
import com.nacionservicios.emv.vectorstore.port.StoredChunk;
import com.zaxxer.hikari.HikariDataSource;
import java.util.List;
import java.util.Map;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/** Los servicios del ecosistema usan hikari auto-commit=false: sin transaccion, JdbcTemplate no persiste nada. */
@Testcontainers
class AutoCommitOffTest {

    @Container
    static PostgreSQLContainer<?> pg = new PostgreSQLContainer<>(
            DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres"));

    static HikariDataSource pool;
    static JdbcTemplate observer;
    static PgVectorStore vectorStore;

    @BeforeAll
    static void setUp() {
        var plain = new DriverManagerDataSource(pg.getJdbcUrl(), pg.getUsername(), pg.getPassword());
        Flyway.configure()
                .dataSource(plain)
                .locations("classpath:db/vectorstore")
                .placeholders(Map.of("vectorDimensions", "384"))
                .load()
                .migrate();
        observer = new JdbcTemplate(plain);

        pool = new HikariDataSource();
        pool.setJdbcUrl(pg.getJdbcUrl());
        pool.setUsername(pg.getUsername());
        pool.setPassword(pg.getPassword());
        pool.setAutoCommit(false);
        vectorStore = PgVectorStore.builder(new JdbcTemplate(pool), new HashingEmbeddingModel())
                .dimensions(384)
                .initializeSchema(false)
                .build();
    }

    @BeforeEach
    void clean() {
        observer.execute("DELETE FROM vector_store");
    }

    private static long committedRows() {
        return observer.queryForObject("SELECT count(*) FROM vector_store", Long.class);
    }

    private static final List<StoredChunk> CHUNKS = List.of(
            new StoredChunk("11111111-1111-1111-1111-111111111111", "uno dos tres", Map.of("source", "a")),
            new StoredChunk("22222222-2222-2222-2222-222222222222", "cuatro cinco seis", Map.of("source", "a")));

    @Test
    void upsert_whenAutoCommitOffAndTransactionManagerPresent_thenRowsAreCommitted() {
        SemanticStore store = new SpringAiSemanticStore(
                vectorStore, new TransactionTemplate(new DataSourceTransactionManager(pool)));

        store.upsert(CHUNKS);

        assertThat(committedRows()).isEqualTo(2);
    }

    @Test
    void deleteBySource_whenAutoCommitOffAndTransactionManagerPresent_thenDeleteIsCommitted() {
        SemanticStore store = new SpringAiSemanticStore(
                vectorStore, new TransactionTemplate(new DataSourceTransactionManager(pool)));
        store.upsert(CHUNKS);

        store.deleteBySource("a");

        assertThat(committedRows()).isZero();
    }
}
