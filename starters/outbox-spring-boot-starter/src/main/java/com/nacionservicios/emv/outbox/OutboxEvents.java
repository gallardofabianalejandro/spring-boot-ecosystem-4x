package com.nacionservicios.emv.outbox;

import java.util.Map;

/** Publicador tipado sobre el outbox: el servicio declara un {@link EventSpec} y publica el record de su evento. */
public class OutboxEvents {

    private final OutboxRecorder recorder;
    private final PayloadSerializer serializer;

    public OutboxEvents(OutboxRecorder recorder, PayloadSerializer serializer) {
        this.recorder = recorder;
        this.serializer = serializer;
    }

    public <T> void publish(EventSpec<T> spec, T event) {
        recorder.record(new OutboxMessage(spec.eventId().apply(event), spec.destination(), spec.key().apply(event),
                spec.type(), serializer.serialize(event), Map.of(), null));
    }
}
