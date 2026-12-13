package com.nacionservicios.emv.outbox;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.function.Function;

/**
 * Describe un tipo de evento: a donde va, su tipo CloudEvents versionado, de donde sale la clave y el id.
 * Se declara una vez por evento (constante) y se publica con {@link OutboxEvents#publish}.
 */
public record EventSpec<T>(String destination, String type, Function<T, String> key, Function<T, UUID> eventId) {

    /** Id determinista = tipo + clave: reintentar la operacion de negocio produce el mismo eventId. */
    public static <T> EventSpec<T> of(String destination, String type, Function<T, String> key) {
        return new EventSpec<>(destination, type, key,
                event -> UUID.nameUUIDFromBytes((type + ":" + key.apply(event)).getBytes(StandardCharsets.UTF_8)));
    }
}
