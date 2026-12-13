-- Tablas del starter saga (copiar a una migracion de Flyway del servicio).
CREATE TABLE saga_instances (
    id            UUID         PRIMARY KEY,
    type          VARCHAR(100) NOT NULL,
    business_key  VARCHAR(200) NOT NULL,
    status        VARCHAR(20)  NOT NULL,
    phase         VARCHAR(12)  NOT NULL,
    step_index    INT          NOT NULL,
    data          TEXT         NOT NULL,
    attempts      INT          NOT NULL DEFAULT 0,
    next_run_at   TIMESTAMP    NOT NULL,
    locked_until  TIMESTAMP,
    deadline_at   TIMESTAMP,
    last_error    TEXT,
    version       BIGINT       NOT NULL DEFAULT 0,
    created_at    TIMESTAMP    NOT NULL,
    updated_at    TIMESTAMP    NOT NULL,
    CONSTRAINT uq_saga_business UNIQUE (type, business_key)
);
CREATE INDEX ix_saga_due ON saga_instances (next_run_at) WHERE status IN ('RUNNING', 'WAITING', 'COMPENSATING');

CREATE TABLE saga_step_log (
    id      BIGSERIAL    PRIMARY KEY,
    saga_id UUID         NOT NULL,
    step    VARCHAR(100) NOT NULL,
    kind    VARCHAR(12)  NOT NULL,
    outcome VARCHAR(12)  NOT NULL,
    error   TEXT,
    at      TIMESTAMP    NOT NULL
);
CREATE INDEX ix_saga_step_log_saga ON saga_step_log (saga_id);
