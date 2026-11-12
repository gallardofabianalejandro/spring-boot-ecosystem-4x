package com.nacionservicios.emv.rag.ingest;

import java.util.Optional;

/** Estado de ingesta persistido por fuente: nunca solo en memoria. */
public interface IngestionStateStore {

    Optional<IngestionState> find(String source);

    void markPending(String source, String contentHash);

    void markDone(String source, String contentHash, int chunkCount);
}
