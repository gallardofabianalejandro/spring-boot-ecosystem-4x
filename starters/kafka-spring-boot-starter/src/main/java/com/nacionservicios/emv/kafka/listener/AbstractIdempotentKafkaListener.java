package com.nacionservicios.emv.kafka.listener;

import com.nacionservicios.emv.core.AppConstants;
import com.nacionservicios.emv.core.idempotency.IdempotencyStore;
import com.nacionservicios.emv.core.idempotency.RequestInProgressException;
import com.nacionservicios.emv.kafka.idempotency.IdempotentKafkaListenerSupport;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.kafka.support.Acknowledgment;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;

/**
 * Template method para un listener de Kafka idempotente. Resuelve el boilerplate
 * que hoy se repite en cada listener del ecosistema — clave determinística,
 * {@code tryAcquire}, deserialización, {@code markCompleted}, MDC, ack y
 * {@code release} + rethrow ante error — y deja al servicio solo la lógica de
 * negocio en {@link #handle(Object, ConsumerRecord)}.
 *
 * <p>No reimplementa idempotencia: compone sobre {@link IdempotentKafkaListenerSupport}
 * y el {@link IdempotencyStore} del core-starter.
 *
 * <pre>{@code
 * @Component
 * public class PagoListener extends AbstractIdempotentKafkaListener<PagoEvent> {
 *
 *     private final RegistrarPagoUseCase useCase;
 *
 *     public PagoListener(IdempotencyStore store, IdempotentKafkaListenerSupport support,
 *                         RegistrarPagoUseCase useCase) {
 *         super(store, support);
 *         this.useCase = useCase;
 *     }
 *
 *     @Override protected Class<PagoEvent> payloadType() { return PagoEvent.class; }
 *
 *     @Override protected void handle(PagoEvent payload, ConsumerRecord<?, ?> record) {
 *         useCase.registrar(payload);
 *     }
 *
 *     @KafkaListener(topics = "pagos", groupId = "reconciliation")
 *     public void listen(ConsumerRecord<String, PagoEvent> record, Acknowledgment ack) {
 *         onMessage(record, ack);
 *     }
 * }
 * }</pre>
 *
 * <p>El método anotado con {@code @KafkaListener} queda en la subclase a
 * propósito: topic, groupId y containerFactory son decisión del servicio, no de
 * la plataforma.
 *
 * <p>Contrato ante error: nunca se hace ack, se libera la clave para que el
 * reintento pueda volver a procesar y se re-lanza la excepción para que la
 * maneje el {@code DefaultErrorHandler} de spring-kafka (con el
 * {@code DeadLetterPublishingRecoverer} del starter, si está configurado).
 */
public abstract class AbstractIdempotentKafkaListener<T> {

    private static final Duration DEFAULT_TTL = Duration.ofMinutes(10);
    private static final String CLOUD_EVENT_ID_HEADER = "ce_id";

    protected final Logger log = LoggerFactory.getLogger(getClass());

    private final IdempotencyStore idempotencyStore;
    private final IdempotentKafkaListenerSupport support;

    protected AbstractIdempotentKafkaListener(IdempotencyStore idempotencyStore) {
        this(idempotencyStore, new IdempotentKafkaListenerSupport());
    }

    protected AbstractIdempotentKafkaListener(IdempotencyStore idempotencyStore,
                                              IdempotentKafkaListenerSupport support) {
        if (idempotencyStore == null || support == null) {
            throw new IllegalArgumentException("idempotencyStore y support son obligatorios");
        }
        this.idempotencyStore = idempotencyStore;
        this.support = support;
    }

    /** Lógica de negocio. Lo único que una subclase está obligada a escribir. */
    protected abstract void handle(T payload, ConsumerRecord<?, ?> record);

    /** Tipo esperado del valor del record, usado por {@link #deserialize(ConsumerRecord)}. */
    protected abstract Class<T> payloadType();

    /**
     * Identidad de negocio del mensaje. Por defecto, el id de CloudEvents (header {@code ce_id}, modo binario) si el
     * productor lo manda: un reenvio del outbox cae en otro offset pero conserva el id. Sin ese header, la clave se
     * arma con topic+partition+offset. Sobreescribir para usar la clave del dominio.
     */
    protected Optional<String> businessKey(ConsumerRecord<?, ?> record) {
        Header header = record.headers().lastHeader(CLOUD_EVENT_ID_HEADER);
        if (header == null || header.value() == null) {
            return Optional.empty();
        }
        String id = new String(header.value(), StandardCharsets.UTF_8);
        return id.isBlank() ? Optional.empty() : Optional.of(id);
    }

    /** TTL de la clave "en curso". Default 10 minutos, igual que el core-starter. */
    protected Duration idempotencyTtl() {
        return DEFAULT_TTL;
    }

    /**
     * Convierte el valor del record al tipo del listener. Por defecto asume que
     * la deserialización ya la hizo el {@code value-deserializer} del consumer
     * (el camino idiomático en Kafka: {@code JsonDeserializer} + trusted
     * packages) y solo verifica el tipo. Sobreescribir para convertir a mano.
     */
    protected T deserialize(ConsumerRecord<?, ?> record) {
        Object value = record.value();
        if (value == null) {
            return null;
        }
        Class<T> type = payloadType();
        if (type.isInstance(value)) {
            return type.cast(value);
        }
        throw new IllegalStateException(("El valor del record es %s y el listener espera %s. "
                + "Configurá el value-deserializer del consumer o sobreescribí deserialize(ConsumerRecord).")
                .formatted(value.getClass().getName(), type.getName()));
    }

    /** Gancho para mensajes ya procesados. El ack lo hace igual el template. */
    protected void onDuplicate(ConsumerRecord<?, ?> record) {
        // por defecto no hace nada
    }

    /**
     * Gancho de fallo, antes del rethrow. Útil para publicar al tópico de
     * descarte por regla de negocio. No captura la excepción: el template la
     * re-lanza siempre para que el reintento lo decida spring-kafka.
     */
    protected void onFailure(ConsumerRecord<?, ?> record, RuntimeException exception) {
        // por defecto no hace nada
    }

    /** Variante para contenedores con ack automático (sin {@code Acknowledgment}). */
    public final void onMessage(ConsumerRecord<?, ?> record) {
        onMessage(record, null);
    }

    /** Template method. Orden fijo: clave, idempotencia, deserialización, negocio, completado, ack. */
    public final void onMessage(ConsumerRecord<?, ?> record, Acknowledgment acknowledgment) {
        if (record == null) {
            throw new IllegalArgumentException("El ConsumerRecord no puede ser null");
        }
        Map<String, String> previousContext = MDC.getCopyOfContextMap();
        Optional<String> business = businessKey(record);
        String idempotencyKey = business.map(support::keyOf).orElseGet(() -> support.keyOf(record));
        try {
            populateMdc(record, idempotencyKey);
            boolean acquired = business
                    .map(key -> support.shouldProcess(idempotencyStore, key, idempotencyTtl()))
                    .orElseGet(() -> support.shouldProcess(idempotencyStore, record, idempotencyTtl()));
            if (acquired) {
                process(record, acknowledgment, idempotencyKey);
            } else {
                skipDuplicate(record, acknowledgment, idempotencyKey);
            }
        } finally {
            restoreMdc(previousContext);
        }
    }

    private void process(ConsumerRecord<?, ?> record, Acknowledgment acknowledgment, String idempotencyKey) {
        try {
            handle(deserialize(record), record);
            idempotencyStore.markCompleted(idempotencyKey);
            acknowledge(acknowledgment);
            log.debug("Mensaje procesado correctamente");
        } catch (RuntimeException e) {
            idempotencyStore.release(idempotencyKey);
            log.error("Fallo procesando el mensaje, no se hace ack y se libera la clave para el reintento", e);
            onFailure(record, e);
            throw e;
        }
    }

    /** Solo se confirma si ya se completo; si esta en curso, quien la tiene puede caer y el mensaje debe volver. */
    private void skipDuplicate(ConsumerRecord<?, ?> record, Acknowledgment acknowledgment, String idempotencyKey) {
        boolean completed = idempotencyStore.statusOf(idempotencyKey)
                .filter(IdempotencyStore.IdempotencyStatus.COMPLETED::equals)
                .isPresent();
        if (!completed) {
            throw new RequestInProgressException(idempotencyKey);
        }
        log.info("Mensaje ya procesado, se descarta sin reprocesar");
        onDuplicate(record);
        acknowledge(acknowledgment);
    }

    private void acknowledge(Acknowledgment acknowledgment) {
        if (acknowledgment != null) {
            acknowledgment.acknowledge();
        }
    }

    private void populateMdc(ConsumerRecord<?, ?> record, String idempotencyKey) {
        String messageId = messageIdOf(record);
        MDC.put(AppConstants.Mdc.MESSAGING_SOURCE, record.topic());
        MDC.put(AppConstants.Mdc.MESSAGE_ID, messageId);
        MDC.put(AppConstants.Mdc.IDEMPOTENCY_KEY, idempotencyKey);
        MDC.put(AppConstants.Mdc.CORRELATION_ID, correlationIdOf(record, messageId));
    }

    private void restoreMdc(Map<String, String> previousContext) {
        if (previousContext != null) {
            MDC.setContextMap(previousContext);
        } else {
            MDC.clear();
        }
    }

    private String messageIdOf(ConsumerRecord<?, ?> record) {
        return "%s-%d-%d".formatted(record.topic(), record.partition(), record.offset());
    }

    /**
     * Correlation-id del header {@code X-Request-ID} si el productor lo propaga;
     * si no, la coordenada del broker — determinística, nunca UUID random, para
     * que una reentrega se correlacione con el intento anterior.
     */
    private String correlationIdOf(ConsumerRecord<?, ?> record, String fallback) {
        Header header = record.headers().lastHeader(AppConstants.CORRELATION_ID_HEADER);
        if (header == null || header.value() == null) {
            return fallback;
        }
        String incoming = new String(header.value(), StandardCharsets.UTF_8)
                .replaceAll(AppConstants.CORRELATION_ID_SANITIZE_REGEX, "");
        return incoming.isBlank() ? fallback : incoming;
    }
}
