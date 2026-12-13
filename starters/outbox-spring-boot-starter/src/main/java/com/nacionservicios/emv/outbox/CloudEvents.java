package com.nacionservicios.emv.outbox;

import java.util.LinkedHashMap;
import java.util.Map;

/** Atributos CloudEvents 1.0 en modo binario que todos los sinks publican igual; cada broker los vuelca a su formato. */
public final class CloudEvents {

    public static final String SPEC_VERSION = "ce_specversion";
    public static final String ID = "ce_id";
    public static final String TYPE = "ce_type";
    public static final String SOURCE = "ce_source";
    public static final String TRACEPARENT = "traceparent";
    public static final String CONTENT_TYPE = "content-type";
    public static final String JSON = "application/json";

    private CloudEvents() {
    }

    /** Cabeceras propias del mensaje y, encima, los atributos CloudEvents; el contenido (content-type) lo pone cada sink. */
    public static Map<String, String> attributes(OutboxMessage message, String source) {
        var all = new LinkedHashMap<>(message.headers());
        all.put(SPEC_VERSION, "1.0");
        all.put(ID, message.id().toString());
        all.put(TYPE, message.type());
        all.put(SOURCE, source);
        if (message.traceparent() != null) {
            all.put(TRACEPARENT, message.traceparent());
        }
        return all;
    }
}
