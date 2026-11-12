package com.nacionservicios.emv.rag;

import static org.assertj.core.api.Assertions.assertThat;

import com.nacionservicios.emv.rag.autoconfigure.RagPlatformProperties;
import com.nacionservicios.emv.rag.ingest.IngestionResult;
import com.nacionservicios.emv.rag.ingest.IngestionService;
import com.nacionservicios.emv.rag.ingest.JdbcIngestionStateStore;
import com.nacionservicios.emv.rag.ingest.TextChunker;
import com.nacionservicios.emv.rag.query.RagService;
import com.nacionservicios.emv.vectorstore.autoconfigure.SpringAiSemanticStore;
import java.util.Map;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/** pgvector real + estado JDBC real + embeddings deterministicos + modelo de chat falso. */
@Testcontainers
class RagEndToEndTest {

    @Container
    static PostgreSQLContainer<?> pg = new PostgreSQLContainer<>(
            DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres"));

    static JdbcTemplate jdbc;
    static IngestionService ingestion;
    static RagService rag;
    static Fakes.RecordingGateway gateway = new Fakes.RecordingGateway();

    @BeforeAll
    static void setUp() {
        var ds = new DriverManagerDataSource(pg.getJdbcUrl(), pg.getUsername(), pg.getPassword());
        Flyway.configure()
                .dataSource(ds)
                .locations("classpath:db/vectorstore", "classpath:db/rag")
                .placeholders(Map.of("vectorDimensions", "384"))
                .load()
                .migrate();
        jdbc = new JdbcTemplate(ds);
        var vectorStore = PgVectorStore.builder(jdbc, new HashingEmbeddingModel())
                .dimensions(384)
                .initializeSchema(false)
                .build();
        var semantic = new SpringAiSemanticStore(vectorStore);
        ingestion = new IngestionService(semantic, new JdbcIngestionStateStore(jdbc), new TextChunker(80, 0));
        rag = new RagService(semantic, gateway, new RagPlatformProperties(true, 3, 0.3, 80, 0, "Sin informacion."));
    }

    private long rows() {
        return jdbc.queryForObject("SELECT count(*) FROM vector_store", Long.class);
    }

    @Test
    void endToEnd_whenIngestTwice_thenNoDuplicatesAndAskUsesContext() {
        String doc = "El cierre de conciliacion corre a las tres de la manana.\n\n"
                + "La receta del bizcochuelo lleva harina y huevos.";

        var first = ingestion.ingest("manual.md", doc);
        long afterFirst = rows();
        var second = ingestion.ingest("manual.md", doc);

        assertThat(first.status()).isEqualTo(IngestionResult.Status.INGESTED);
        assertThat(second.status()).isEqualTo(IngestionResult.Status.SKIPPED);
        assertThat(rows()).isEqualTo(afterFirst);
        assertThat(jdbc.queryForObject("SELECT status FROM rag_ingestion WHERE source='manual.md'", String.class))
                .isEqualTo("DONE");

        var answer = rag.ask("a que hora corre el cierre de conciliacion");
        assertThat(answer.answered()).isTrue();
        assertThat(answer.sources()).containsExactly("manual.md");
        assertThat(gateway.calls.getLast()[1]).contains("cierre de conciliacion");

        var unrelated = rag.ask("xyzzy plugh quux");
        assertThat(unrelated.answered()).isFalse();
    }
}
