-- Tabla de webhook-spring-boot-starter (entregas recibidas, idempotentes por proveedor + id de evento).
CREATE TABLE webhook_events (
    id          UUID         PRIMARY KEY,
    provider    VARCHAR(100) NOT NULL,
    event_id    VARCHAR(200) NOT NULL,
    payload     BYTEA        NOT NULL,
    status      VARCHAR(12)  NOT NULL,
    received_at TIMESTAMP    NOT NULL,
    processed_at TIMESTAMP,
    CONSTRAINT uq_webhook_event UNIQUE (provider, event_id)
);
CREATE INDEX ix_webhook_pending ON webhook_events (received_at) WHERE status = 'RECEIVED';
