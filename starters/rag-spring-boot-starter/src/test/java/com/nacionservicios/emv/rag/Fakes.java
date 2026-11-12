package com.nacionservicios.emv.rag;

import com.nacionservicios.emv.ai.gateway.AiGateway;
import com.nacionservicios.emv.ai.gateway.AiResponse;
import com.nacionservicios.emv.rag.ingest.IngestionState;
import com.nacionservicios.emv.rag.ingest.IngestionStateStore;
import com.nacionservicios.emv.vectorstore.port.SearchHit;
import com.nacionservicios.emv.vectorstore.port.SemanticStore;
import com.nacionservicios.emv.vectorstore.port.StoredChunk;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class Fakes {

    private Fakes() {}

    public static class InMemoryState implements IngestionStateStore {
        public final Map<String, IngestionState> states = new LinkedHashMap<>();

        @Override
        public Optional<IngestionState> find(String source) {
            return Optional.ofNullable(states.get(source));
        }

        @Override
        public void markPending(String source, String contentHash) {
            states.put(source, new IngestionState(source, contentHash, 0, IngestionState.Status.PENDING));
        }

        @Override
        public void markDone(String source, String contentHash, int chunkCount) {
            states.put(source, new IngestionState(source, contentHash, chunkCount, IngestionState.Status.DONE));
        }
    }

    public static class InMemoryStore implements SemanticStore {
        public final Map<String, StoredChunk> chunks = new LinkedHashMap<>();
        public int upsertCalls;
        public int deleteCalls;
        public boolean failOnUpsert;
        public List<SearchHit> searchResult = new ArrayList<>();

        @Override
        public void upsert(List<StoredChunk> toStore) {
            upsertCalls++;
            if (failOnUpsert) {
                throw new IllegalStateException("caida simulada");
            }
            toStore.forEach(c -> chunks.put(c.id(), c));
        }

        @Override
        public List<SearchHit> search(String query, int topK, double threshold) {
            return searchResult;
        }

        @Override
        public void deleteBySource(String source) {
            deleteCalls++;
            chunks.values().removeIf(c -> source.equals(c.metadata().get("source")));
        }
    }

    public static class RecordingGateway implements AiGateway {
        public final List<String[]> calls = new ArrayList<>();

        @Override
        public AiResponse ask(String systemPrompt, String userPrompt) {
            calls.add(new String[] {systemPrompt, userPrompt});
            return new AiResponse("respuesta del modelo", 1, 1, "fake");
        }
    }
}
