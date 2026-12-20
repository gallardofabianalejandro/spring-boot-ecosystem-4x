-- Tabla de eventsourcing-spring-boot-starter. Solo se inserta.
CREATE TABLE event_store (
    position    BIGSERIAL    PRIMARY KEY,
    stream_id   VARCHAR(200) NOT NULL,
    version     BIGINT       NOT NULL,
    event_type  VARCHAR(100) NOT NULL,
    payload     TEXT         NOT NULL,
    recorded_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_event_store_stream_version UNIQUE (stream_id, version)
);
