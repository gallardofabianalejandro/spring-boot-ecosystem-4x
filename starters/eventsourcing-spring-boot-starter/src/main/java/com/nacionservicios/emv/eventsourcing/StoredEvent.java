package com.nacionservicios.emv.eventsourcing;

import java.time.Instant;

/** Evento leido del almacen. {@code position} ordena entre streams; {@code version} ordena dentro del stream. */
public record StoredEvent(long position, String streamId, long version, Object data, Instant recordedAt) {
}
