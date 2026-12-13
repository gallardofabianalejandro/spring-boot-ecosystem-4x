CREATE TABLE IF NOT EXISTS outbox_events
(
    id              UUID PRIMARY KEY,
    destination     TEXT NOT NULL,
    message_key     TEXT,
    event_type      TEXT NOT NULL,
    payload         TEXT NOT NULL,
    headers         TEXT NOT NULL DEFAULT '',
    traceparent     TEXT,
    status          TEXT NOT NULL,
    attempts        INT NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMP WITH TIME ZONE NOT NULL,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    sent_at         TIMESTAMP WITH TIME ZONE,
    last_error      TEXT
);
CREATE INDEX IF NOT EXISTS outbox_events_pending_idx ON outbox_events (next_attempt_at) WHERE status = 'PENDING';
CREATE INDEX IF NOT EXISTS outbox_events_sent_idx ON outbox_events (sent_at) WHERE status = 'SENT';
