-- Tabla del InboxExecutor (consumidor idempotente: marca y efecto en la misma transaccion).
CREATE TABLE inbox (
    consumer    VARCHAR(100) NOT NULL,
    source      VARCHAR(100) NOT NULL,
    event_id    VARCHAR(255) NOT NULL,
    received_at TIMESTAMP    NOT NULL DEFAULT now(),
    PRIMARY KEY (consumer, source, event_id)
);
