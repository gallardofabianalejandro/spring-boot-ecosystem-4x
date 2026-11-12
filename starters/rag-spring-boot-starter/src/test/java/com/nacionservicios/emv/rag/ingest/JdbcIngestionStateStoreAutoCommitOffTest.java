package com.nacionservicios.emv.rag.ingest;

import static org.assertj.core.api.Assertions.assertThat;

import com.zaxxer.hikari.HikariDataSource;
import java.util.Map;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/** Con hikari auto-commit=false el estado de ingesta debe commitearse: es lo que hace idempotente el re-run. */
@Testcontainers
class JdbcIngestionStateStoreAutoCommitOffTest {

    @Container
    static PostgreSQLContainer<?> pg = new PostgreSQLContainer<>(
            DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres"));

    static HikariDataSource pool;
    static JdbcTemplate observer;

    @BeforeAll
    static void setUp() {
        var plain = new DriverManagerDataSource(pg.getJdbcUrl(), pg.getUsername(), pg.getPassword());
        Flyway.configure()
                .dataSource(plain)
                .locations("classpath:db/rag")
                .placeholders(Map.of())
                .load()
                .migrate();
        observer = new JdbcTemplate(plain);
        pool = new HikariDataSource();
        pool.setJdbcUrl(pg.getJdbcUrl());
        pool.setUsername(pg.getUsername());
        pool.setPassword(pg.getPassword());
        pool.setAutoCommit(false);
    }

    @Test
    void markDone_whenAutoCommitOffWithTransactionTemplate_thenStateIsCommitted() {
        var store = new JdbcIngestionStateStore(
                new JdbcTemplate(pool), new TransactionTemplate(new DataSourceTransactionManager(pool)));

        store.markPending("doc.md", "h1");
        store.markDone("doc.md", "h1", 3);

        String status = observer.queryForObject("SELECT status FROM rag_ingestion WHERE source='doc.md'", String.class);
        assertThat(status).isEqualTo("DONE");
        assertThat(store.find("doc.md")).get().extracting(IngestionState::chunkCount).isEqualTo(3);
    }
}
