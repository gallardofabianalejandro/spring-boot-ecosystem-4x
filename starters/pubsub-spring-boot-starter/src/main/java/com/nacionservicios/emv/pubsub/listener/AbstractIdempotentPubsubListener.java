package com.nacionservicios.emv.pubsub.listener;

import com.google.cloud.spring.pubsub.support.BasicAcknowledgeablePubsubMessage;
import com.google.cloud.spring.pubsub.support.converter.PubSubMessageConverter;
import com.google.cloud.spring.pubsub.support.converter.SimplePubSubMessageConverter;
import com.google.pubsub.v1.PubsubMessage;
import com.nacionservicios.emv.core.AppConstants;
import com.nacionservicios.emv.core.idempotency.IdempotencyStore;
import com.nacionservicios.emv.pubsub.support.IdempotentPubsubAckSupport;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Template method para un listener de Pub/Sub idempotente. Gemelo de
 * {@code AbstractIdempotentKafkaListener}: mismos métodos abstractos
 * ({@code handle} / {@code payloadType}), mismos ganchos
 * ({@code businessKey}, {@code idempotencyTtl}, {@code deserialize},
 * {@code onDuplicate}, {@code onFailure}) y el mismo contrato ante error.
 *
 * <p>No reimplementa idempotencia: compone sobre {@link IdempotentPubsubAckSupport}
 * y el {@link IdempotencyStore} del core-starter.
 *
 * <p>Implementa {@link Consumer} de {@link BasicAcknowledgeablePubsubMessage},
 * que es exactamente la firma que espera
 * {@code PubSubTemplate.subscribe(subscription, consumer)} — el listener se
 * suscribe sin adaptador intermedio:
 *
 * <pre>{@code
 * @Component
 * public class PagoListener extends AbstractIdempotentPubsubListener<PagoEvent> {
 *
 *     private final RegistrarPagoUseCase useCase;
 *
 *     public PagoListener(IdempotencyStore store, IdempotentPubsubAckSupport support,
 *                         PubSubMessageConverter converter, RegistrarPagoUseCase useCase) {
 *         super(store, support, converter);
 *         this.useCase = useCase;
 *     }
 *
 *     @Override protected Class<PagoEvent> payloadType() { return PagoEvent.class; }
 *
 *     @Override protected void handle(PagoEvent payload, BasicAcknowledgeablePubsubMessage message) {
 *         useCase.registrar(payload);
 *     }
 * }
 *
 * pubSubTemplate.subscribe("pagos-sub", pagoListener);
 * }</pre>
 *
 * <p>Contrato ante error: {@code release} de la clave, {@code nack} del mensaje
 * (para que el broker lo reentregue) y re-lanzado de la excepción — nunca
 * {@code ack} y nunca {@code markCompleted}.
 */
public abstract class AbstractIdempotentPubsubListener<T> implements Consumer<BasicAcknowledgeablePubsubMessage> {

    private static final String CLOUD_EVENT_ID_ATTRIBUTE = "ce_id";
    private static final Duration DEFAULT_TTL = Duration.ofMinutes(10);

    protected final Logger log = LoggerFactory.getLogger(getClass());

    private final IdempotencyStore idempotencyStore;
    private final IdempotentPubsubAckSupport support;
    private final PubSubMessageConverter converter;

    protected AbstractIdempotentPubsubListener(IdempotencyStore idempotencyStore) {
        this(idempotencyStore, new IdempotentPubsubAckSupport());
    }

    protected AbstractIdempotentPubsubListener(IdempotencyStore idempotencyStore,
                                               IdempotentPubsubAckSupport support) {
        this(idempotencyStore, support, new SimplePubSubMessageConverter());
    }

    /**
     * El converter por defecto ({@code SimplePubSubMessageConverter}) solo
     * resuelve {@code String}, {@code byte[]} y {@code ByteString}. Para POJOs
     * hay que inyectar un {@code JacksonPubSubMessageConverter} — el starter no
     * lo registra para no imponer Jackson a quien consume bytes crudos.
     */
    protected AbstractIdempotentPubsubListener(IdempotencyStore idempotencyStore,
                                               IdempotentPubsubAckSupport support,
                                               PubSubMessageConverter converter) {
        if (idempotencyStore == null || support == null || converter == null) {
            throw new IllegalArgumentException("idempotencyStore, support y converter son obligatorios");
        }
        this.idempotencyStore = idempotencyStore;
        this.support = support;
        this.converter = converter;
    }

    /** Lógica de negocio. Lo único que una subclase está obligada a escribir. */
    protected abstract void handle(T payload, BasicAcknowledgeablePubsubMessage message);

    /** Tipo esperado del payload, usado por {@link #deserialize(BasicAcknowledgeablePubsubMessage)}. */
    protected abstract Class<T> payloadType();

    /**
     * Identidad de negocio del mensaje. Por defecto, el atributo {@code ce_id} de CloudEvents si el productor lo manda:
     * un reenvio del outbox genera otro {@code messageId} pero conserva el id del evento. Sin ese atributo, la clave se
     * arma con el {@code messageId} del broker, que protege contra reentregas pero no contra una republicacion.
     */
    protected Optional<String> businessKey(BasicAcknowledgeablePubsubMessage message) {
        String id = message.getPubsubMessage().getAttributesMap().get(CLOUD_EVENT_ID_ATTRIBUTE);
        return id == null || id.isBlank() ? Optional.empty() : Optional.of(id);
    }

    /** TTL de la clave "en curso". Default 10 minutos, igual que el core-starter. */
    protected Duration idempotencyTtl() {
        return DEFAULT_TTL;
    }

    /** Conversión del payload con el {@code PubSubMessageConverter} configurado. */
    protected T deserialize(BasicAcknowledgeablePubsubMessage message) {
        return converter.fromPubSubMessage(message.getPubsubMessage(), payloadType());
    }

    /** Gancho para mensajes ya procesados. El ack lo hace igual el template. */
    protected void onDuplicate(BasicAcknowledgeablePubsubMessage message) {
        // por defecto no hace nada
    }

    /**
     * Gancho de fallo, antes del {@code nack} y del rethrow. Punto de enganche
     * natural de {@code PubsubDeadLetterPublisher} para el descarte por regla de
     * negocio.
     */
    protected void onFailure(BasicAcknowledgeablePubsubMessage message, RuntimeException exception) {
        // por defecto no hace nada
    }

    @Override
    public final void accept(BasicAcknowledgeablePubsubMessage message) {
        onMessage(message);
    }

    /** Template method. Orden fijo: clave, idempotencia, deserialización, negocio, completado, ack. */
    public final void onMessage(BasicAcknowledgeablePubsubMessage message) {
        if (message == null || message.getPubsubMessage() == null) {
            throw new IllegalArgumentException("El mensaje de Pub/Sub no puede ser null");
        }
        Map<String, String> previousContext = MDC.getCopyOfContextMap();
        Optional<String> business = businessKey(message);
        String messageId = message.getPubsubMessage().getMessageId();
        String idempotencyKey = support.keyOf(business.orElse(messageId));
        try {
            populateMdc(message, messageId, idempotencyKey);
            if (support.shouldProcess(idempotencyStore, business.orElse(messageId), idempotencyTtl())) {
                process(message, idempotencyKey);
            } else {
                skipDuplicate(message, idempotencyKey);
            }
        } finally {
            restoreMdc(previousContext);
        }
    }

    private void process(BasicAcknowledgeablePubsubMessage message, String idempotencyKey) {
        try {
            handle(deserialize(message), message);
            idempotencyStore.markCompleted(idempotencyKey);
            message.ack();
            log.debug("Mensaje procesado correctamente");
        } catch (RuntimeException e) {
            idempotencyStore.release(idempotencyKey);
            log.error("Fallo procesando el mensaje, se hace nack y se libera la clave para la reentrega", e);
            onFailure(message, e);
            message.nack();
            throw e;
        }
    }

    /** Solo se confirma si ya se completo; si esta en curso, quien la tiene puede caer y el mensaje debe volver. */
    private void skipDuplicate(BasicAcknowledgeablePubsubMessage message, String idempotencyKey) {
        boolean completed = idempotencyStore.statusOf(idempotencyKey)
                .filter(IdempotencyStore.IdempotencyStatus.COMPLETED::equals)
                .isPresent();
        if (!completed) {
            log.info("Mensaje en curso en otro consumidor, se hace nack para que se reentregue");
            message.nack();
            return;
        }
        log.info("Mensaje ya procesado, se descarta sin reprocesar");
        onDuplicate(message);
        message.ack();
    }

    private void populateMdc(BasicAcknowledgeablePubsubMessage message, String messageId, String idempotencyKey) {
        MDC.put(AppConstants.Mdc.MESSAGING_SOURCE, sourceOf(message));
        MDC.put(AppConstants.Mdc.MESSAGE_ID, messageId);
        MDC.put(AppConstants.Mdc.IDEMPOTENCY_KEY, idempotencyKey);
        MDC.put(AppConstants.Mdc.CORRELATION_ID, correlationIdOf(message.getPubsubMessage(), messageId));
    }

    private void restoreMdc(Map<String, String> previousContext) {
        if (previousContext != null) {
            MDC.setContextMap(previousContext);
        } else {
            MDC.clear();
        }
    }

    private String sourceOf(BasicAcknowledgeablePubsubMessage message) {
        return message.getProjectSubscriptionName() == null
                ? ""
                : message.getProjectSubscriptionName().getSubscription();
    }

    /**
     * Correlation-id del atributo {@code X-Request-ID} si el productor lo
     * propaga; si no, el {@code messageId} — determinístico, nunca UUID random,
     * para que una reentrega se correlacione con el intento anterior.
     */
    private String correlationIdOf(PubsubMessage message, String fallback) {
        String incoming = message.getAttributesMap().get(AppConstants.CORRELATION_ID_HEADER);
        if (incoming == null) {
            return fallback;
        }
        String sanitized = incoming.replaceAll(AppConstants.CORRELATION_ID_SANITIZE_REGEX, "");
        return sanitized.isBlank() ? fallback : sanitized;
    }
}
