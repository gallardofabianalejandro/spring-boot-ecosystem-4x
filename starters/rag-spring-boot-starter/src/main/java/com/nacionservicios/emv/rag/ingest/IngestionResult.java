package com.nacionservicios.emv.rag.ingest;

public record IngestionResult(String source, Status status, int chunks) {

    public enum Status {
        INGESTED,
        SKIPPED
    }
}
