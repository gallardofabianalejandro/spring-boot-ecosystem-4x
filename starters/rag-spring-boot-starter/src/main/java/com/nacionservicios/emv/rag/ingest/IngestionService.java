package com.nacionservicios.emv.rag.ingest;

import com.nacionservicios.emv.vectorstore.port.SemanticStore;
import com.nacionservicios.emv.vectorstore.port.StoredChunk;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Ingesta idempotente: ids derivados del contenido, estado PENDING persistido antes de escribir, DONE al final.
 * Reintentar tras una caida a mitad de camino converge al mismo resultado sin duplicados.
 */
public class IngestionService {

    private static final Logger log = LoggerFactory.getLogger(IngestionService.class);

    private final SemanticStore store;
    private final IngestionStateStore stateStore;
    private final TextChunker chunker;

    public IngestionService(SemanticStore store, IngestionStateStore stateStore, TextChunker chunker) {
        this.store = store;
        this.stateStore = stateStore;
        this.chunker = chunker;
    }

    public IngestionResult ingest(String source, String content) {
        if (source == null || source.isBlank() || content == null || content.isBlank()) {
            throw new IllegalArgumentException("source y content son obligatorios");
        }
        String hash = sha256(content);
        var current = stateStore.find(source);
        if (current.isPresent()
                && current.get().status() == IngestionState.Status.DONE
                && current.get().contentHash().equals(hash)) {
            return new IngestionResult(source, IngestionResult.Status.SKIPPED, current.get().chunkCount());
        }

        stateStore.markPending(source, hash);
        List<StoredChunk> chunks = toChunks(source, content);
        store.deleteBySource(source);
        store.upsert(chunks);
        stateStore.markDone(source, hash, chunks.size());
        log.info("Ingesta completada source={} chunks={}", source, chunks.size());
        return new IngestionResult(source, IngestionResult.Status.INGESTED, chunks.size());
    }

    private List<StoredChunk> toChunks(String source, String content) {
        List<String> parts = chunker.split(content);
        List<StoredChunk> chunks = new ArrayList<>();
        for (int i = 0; i < parts.size(); i++) {
            String id = UUID.nameUUIDFromBytes((source + "#" + i + "#" + sha256(parts.get(i))).getBytes(StandardCharsets.UTF_8))
                    .toString();
            chunks.add(new StoredChunk(id, parts.get(i), Map.of("source", source, "chunkIndex", i)));
        }
        return chunks;
    }

    private static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
