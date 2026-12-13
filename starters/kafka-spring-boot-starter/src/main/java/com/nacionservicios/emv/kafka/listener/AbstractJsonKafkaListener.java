package com.nacionservicios.emv.kafka.listener;

import com.nacionservicios.emv.core.idempotency.IdempotencyStore;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.support.converter.ConversionException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Listener idempotente para eventos JSON (String) como los que publica el outbox. Deserializa con el JsonMapper de la
 * aplicacion; un JSON invalido falla con {@link ConversionException}, que el manejador de errores no reintenta y deriva
 * al dead-letter.
 */
public abstract class AbstractJsonKafkaListener<T> extends AbstractIdempotentKafkaListener<T> {

    private final JsonMapper json;

    protected AbstractJsonKafkaListener(IdempotencyStore store, JsonMapper json) {
        super(store);
        this.json = json;
    }

    @Override
    protected T deserialize(ConsumerRecord<?, ?> record) {
        try {
            return json.readValue(String.valueOf(record.value()), payloadType());
        } catch (JacksonException e) {
            throw new ConversionException("Evento JSON invalido en " + record.topic() + "-" + record.partition()
                    + "@" + record.offset(), e);
        }
    }
}
