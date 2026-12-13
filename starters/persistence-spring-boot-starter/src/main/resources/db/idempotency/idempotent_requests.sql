-- Tabla del JdbcIdempotentRequestStore (idempotencia por request con resultado guardado).
CREATE TABLE idempotent_requests (
    key         VARCHAR(255) PRIMARY KEY,
    fingerprint VARCHAR(64)  NOT NULL,
    result      TEXT,
    expires_at  TIMESTAMP    NOT NULL
);
