-- Tabla del starter jobs (copiar a una migracion de Flyway del servicio).
CREATE TABLE jobs (
    id           UUID         PRIMARY KEY,
    type         VARCHAR(100) NOT NULL,
    dedupe_key   VARCHAR(200),
    payload      TEXT         NOT NULL,
    status       VARCHAR(12)  NOT NULL,
    attempts     INT          NOT NULL DEFAULT 0,
    next_run_at  TIMESTAMP    NOT NULL,
    locked_until TIMESTAMP,
    last_error   TEXT,
    version      BIGINT       NOT NULL DEFAULT 0,
    created_at   TIMESTAMP    NOT NULL,
    updated_at   TIMESTAMP    NOT NULL,
    CONSTRAINT uq_jobs_dedupe UNIQUE (type, dedupe_key)
);
CREATE INDEX ix_jobs_due ON jobs (next_run_at) WHERE status IN ('PENDING', 'RUNNING');
