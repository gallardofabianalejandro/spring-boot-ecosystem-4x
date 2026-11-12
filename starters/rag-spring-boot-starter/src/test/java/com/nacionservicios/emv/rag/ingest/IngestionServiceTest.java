package com.nacionservicios.emv.rag.ingest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nacionservicios.emv.rag.Fakes;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class IngestionServiceTest {

    private static final String DOC = "El cierre de conciliacion corre a las tres.\n\nEl proceso uno compara ADAN contra PMS.";

    private Fakes.InMemoryStore store;
    private Fakes.InMemoryState state;
    private IngestionService service;

    @BeforeEach
    void setUp() {
        store = new Fakes.InMemoryStore();
        state = new Fakes.InMemoryState();
        service = new IngestionService(store, state, new TextChunker(60, 0));
    }

    @Test
    void ingest_whenNewSource_thenChunksStoredAndStateDone() {
        var result = service.ingest("manual.md", DOC);

        assertThat(result.status()).isEqualTo(IngestionResult.Status.INGESTED);
        assertThat(result.chunks()).isEqualTo(store.chunks.size()).isGreaterThan(1);
        assertThat(state.find("manual.md")).get().extracting(IngestionState::status).isEqualTo(IngestionState.Status.DONE);
        assertThat(store.chunks.values()).allMatch(c -> "manual.md".equals(c.metadata().get("source")));
    }

    @Test
    void ingest_whenSameContentTwice_thenSecondIsSkippedWithoutTouchingStore() {
        service.ingest("manual.md", DOC);
        int upserts = store.upsertCalls;

        var second = service.ingest("manual.md", DOC);

        assertThat(second.status()).isEqualTo(IngestionResult.Status.SKIPPED);
        assertThat(store.upsertCalls).isEqualTo(upserts);
    }

    @Test
    void ingest_whenContentChanged_thenOldChunksReplaced() {
        service.ingest("manual.md", DOC);
        var result = service.ingest("manual.md", "Contenido nuevo y distinto.");

        assertThat(result.status()).isEqualTo(IngestionResult.Status.INGESTED);
        assertThat(store.chunks.values()).extracting(c -> c.content()).containsExactly("Contenido nuevo y distinto.");
    }

    @Test
    void ingest_whenIdsComputedTwice_thenDeterministic() {
        service.ingest("a.md", DOC);
        Set<String> first = store.chunks.keySet().stream().collect(Collectors.toSet());

        var other = new Fakes.InMemoryStore();
        new IngestionService(other, new Fakes.InMemoryState(), new TextChunker(60, 0)).ingest("a.md", DOC);

        assertThat(other.chunks.keySet()).isEqualTo(first);
    }

    @Test
    void ingest_whenCrashAfterPending_thenRerunCompletesWithSameIds() {
        store.failOnUpsert = true;
        assertThatThrownBy(() -> service.ingest("manual.md", DOC)).isInstanceOf(IllegalStateException.class);
        assertThat(state.find("manual.md")).get().extracting(IngestionState::status).isEqualTo(IngestionState.Status.PENDING);

        store.failOnUpsert = false;
        var result = service.ingest("manual.md", DOC);

        assertThat(result.status()).isEqualTo(IngestionResult.Status.INGESTED);
        assertThat(state.find("manual.md")).get().extracting(IngestionState::status).isEqualTo(IngestionState.Status.DONE);
        int stored = store.chunks.size();

        service.ingest("manual.md", DOC);
        assertThat(store.chunks).hasSize(stored);
    }

    @Test
    void ingest_whenBlankContent_thenRejected() {
        assertThatThrownBy(() -> service.ingest("vacio.md", "  ")).isInstanceOf(IllegalArgumentException.class);
    }
}
