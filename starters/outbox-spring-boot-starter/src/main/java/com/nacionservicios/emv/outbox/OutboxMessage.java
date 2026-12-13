package com.nacionservicios.emv.outbox;

import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Mensaje a publicar: {@code id} es el eventId estable (ce_id) y no cambia entre reintentos. */
public record OutboxMessage(
        UUID id,
        String destination,
        @Nullable String key,
        String type,
        String payload,
        Map<String, String> headers,
        @Nullable String traceparent) {

    public OutboxMessage {
        headers = Map.copyOf(headers);
    }

    public static OutboxMessage of(String destination, @Nullable String key, String type, String payload) {
        return new OutboxMessage(UUID.randomUUID(), destination, key, type, payload, Map.of(), null);
    }

    public OutboxMessage withHeader(String name, String value) {
        var all = new java.util.LinkedHashMap<>(headers);
        all.put(name, value);
        return new OutboxMessage(id, destination, key, type, payload, all, traceparent);
    }

    OutboxMessage withTraceparent(@Nullable String value) {
        return new OutboxMessage(id, destination, key, type, payload, headers, value);
    }
}
