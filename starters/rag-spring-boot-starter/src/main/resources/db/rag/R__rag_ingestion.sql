CREATE TABLE IF NOT EXISTS rag_ingestion (
    source       varchar(512) PRIMARY KEY,
    content_hash varchar(64)  NOT NULL,
    chunk_count  integer      NOT NULL DEFAULT 0,
    status       varchar(16)  NOT NULL,
    updated_at   timestamptz  NOT NULL DEFAULT now()
);
