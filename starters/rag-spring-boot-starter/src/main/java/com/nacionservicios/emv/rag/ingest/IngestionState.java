package com.nacionservicios.emv.rag.ingest;

public record IngestionState(String source, String contentHash, int chunkCount, Status status) {

    public enum Status {
        PENDING,
        DONE
    }
}
