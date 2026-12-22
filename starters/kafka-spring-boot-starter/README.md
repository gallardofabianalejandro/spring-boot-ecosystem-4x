# kafka-spring-boot-starter

Autoconfiguracion de Apache Kafka para el ecosistema `spring-boot-ecosystem-4x`.

## Que expone

| Bean | Condicion | Reemplazable |
|---|---|---|
| `IdempotentKafkaListenerSupport` | `ConsumerRecord` en classpath (via `spring-boot-starter-kafka`) | si, `@ConditionalOnMissingBean` |
| `DeadLetterPublishingRecoverer` | hay un `KafkaTemplate` en contexto + `app.infra.kafka.dead-letter.enabled=true` | si, `@ConditionalOnMissingBean` |

Ademas expone la clase base `AbstractIdempotentKafkaListener<T>` (no es un bean: la extiende
el listener del servicio), que es la forma recomendada de escribir un consumidor idempotente.

## Properties (`app.infra.kafka.*`)

| Property | Tipo | Default | Descripcion |
|---|---|---|---|
| `app.infra.kafka.enabled` | boolean | `true` | Apaga todo el starter |
| `app.infra.kafka.outbox.enabled` | boolean | `false` | Reservado para el patron outbox |
| `app.infra.kafka.dead-letter.enabled` | boolean | `true` | Registra el `DeadLetterPublishingRecoverer` |
| `app.infra.kafka.dead-letter.suffix` | String | `-dlq` | Sufijo del topico de dead-letter |

## Idempotencia y ack manual

Regla dura del proyecto: nunca hacer ack hasta confirmar el procesamiento completo. El
listener debe usar `AckMode.MANUAL`:

```yaml
spring:
  kafka:
    consumer:
      enable-auto-commit: false
    listener:
      ack-mode: manual
```

> **Limite:** el `IdempotencyStore` no es transaccional con el efecto (toma la clave, ejecuta y marca en pasos separados). Si el proceso muere entre tomar la clave y aplicar el efecto, la reentrega se descarta y el efecto se pierde. Cuando el efecto no se puede perder, usar el `InboxExecutor` del starter `persistence` (marca y efecto en una transaccion).

### Forma recomendada: `AbstractIdempotentKafkaListener<T>` (template method)

La clase base resuelve todo el boilerplate — clave determinística, `tryAcquire`,
deserialización, `markCompleted`, MDC, ack, y `release` + rethrow ante error — y deja al
servicio solo la lógica de negocio. Es la misma forma que
`AbstractIdempotentPubsubListener<T>` del starter de Pub/Sub: mismos métodos abstractos,
mismos ganchos, mismo contrato ante error.

```java
@Component
public class PagoListener extends AbstractIdempotentKafkaListener<PagoEvent> {

    private final RegistrarPagoUseCase useCase;

    public PagoListener(IdempotencyStore store, IdempotentKafkaListenerSupport support,
                        RegistrarPagoUseCase useCase) {
        super(store, support);
        this.useCase = useCase;
    }

    @Override
    protected Class<PagoEvent> payloadType() {
        return PagoEvent.class;
    }

    @Override
    protected void handle(PagoEvent payload, ConsumerRecord<?, ?> record) {
        useCase.registrar(payload);
    }

    @KafkaListener(topics = "pagos", groupId = "reconciliation")
    public void listen(ConsumerRecord<String, PagoEvent> record, Acknowledgment ack) {
        onMessage(record, ack);
    }
}
```

El método anotado con `@KafkaListener` queda en la subclase a propósito: topic, `groupId` y
`containerFactory` son decisión del servicio, no de la plataforma. Si el contenedor no usa
ack manual, existe `onMessage(record)` sin `Acknowledgment`.

| Miembro | Obligatorio | Default |
|---|---|---|
| `handle(T payload, ConsumerRecord<?,?> record)` | sí | — |
| `payloadType()` | sí | — |
| `businessKey(record)` | no | `Optional.empty()` → clave por topic+partition+offset |
| `idempotencyTtl()` | no | `10m` |
| `deserialize(record)` | no | verifica que `record.value()` sea del `payloadType()` |
| `onDuplicate(record)` | no | no-op (el ack lo hace igual el template) |
| `onFailure(record, exception)` | no | no-op, se ejecuta antes del rethrow |

Comportamiento del template:

| Situación | Idempotencia | Ack | Excepción |
|---|---|---|---|
| Primera entrega OK | `tryAcquire` + `markCompleted` | `acknowledge()` | — |
| Duplicado ya completado | no toca el store | `acknowledge()` | — |
| Duplicado en curso | no toca el store | **no acka** | `RequestInProgressException`: se reintenta cada 10 s, sin DLT |
| `handle` falla | `release(key)` | **no acka** | re-lanza (la maneja `DefaultErrorHandler` / DLT) |

MDC poblado durante `handle` con la convención del `core-starter` (`AppConstants.Mdc`):
`messagingSource` (topic), `messageId` (`topic-partition-offset`), `idempotencyKey` y
`correlationId`. El `correlationId` sale del header `X-Request-ID` si el productor lo
propaga; si no, de la coordenada del broker — determinístico, nunca UUID random. El contexto
de MDC previo se restaura al salir (mismo criterio que `MdcCorrelationIdFilter`).

**Deserialización**: por defecto la hace el `value-deserializer` del consumer (el camino
idiomático de Kafka: `JsonDeserializer` + `spring.kafka.consumer.properties.spring.json.trusted.packages`).
`deserialize(...)` solo verifica el tipo y falla con un mensaje explícito si no coincide.
Para convertir a mano, sobreescribir `deserialize(ConsumerRecord)`.

**`businessKey`**: la clave por defecto es `topic+partition+offset`, que protege contra la
reentrega del mismo record. Si el productor puede **republicar** el mismo evento de negocio
(otro offset, misma operación), devolver la clave del dominio en `businessKey(...)`.

### Forma manual (también soportada)

Sigue siendo válida para casos donde el template method no aplica: ack fuera de orden,
batch listeners, o control fino de cuándo se adquiere y se libera la clave.

```java
@KafkaListener(topics = "pagos", groupId = "reconciliation")
public void onMessage(ConsumerRecord<String, String> record, Acknowledgment ack) {
    if (!idempotentKafkaListenerSupport.shouldProcess(idempotencyStore, record)) {
        var completado = idempotencyStore.statusOf(idempotentKafkaListenerSupport.keyOf(record))
                .filter(IdempotencyStore.IdempotencyStatus.COMPLETED::equals).isPresent();
        if (!completado) {
            throw new RequestInProgressException(idempotentKafkaListenerSupport.keyOf(record));
        }
        ack.acknowledge();
        return;
    }
    try {
        procesar(record.value());
        idempotencyStore.markCompleted(idempotentKafkaListenerSupport.keyOf(record));
        ack.acknowledge();
    } catch (Exception e) {
        idempotencyStore.release(idempotentKafkaListenerSupport.keyOf(record));
        throw e;
    }
}
```

La clave se arma con `IdempotencyKeyGenerator.of(topic, partition, offset)` — deterministica,
nunca UUID random, para que un re-run (rolling update, retry manual) no reprocese un mensaje
ya confirmado. Para una clave de negocio: `support.keyOf(id)` /
`support.shouldProcess(store, id[, ttl])`.

## Dead-letter

Si hay un bean `KafkaTemplate` en el contexto (lo aporta el consumidor via `spring-kafka`),
se registra un `DeadLetterPublishingRecoverer` que publica en `<topic><sufijo>` (default
`-dlq`). Se conecta a un `DefaultErrorHandler` como cualquier recoverer de spring-kafka:

```java
@Bean
DefaultErrorHandler errorHandler(DeadLetterPublishingRecoverer recoverer) {
    return new DefaultErrorHandler(recoverer, new FixedBackOff(1000L, 3));
}
```

## Uso en un consumidor

```xml
<dependency>
    <groupId>com.nacionservicios.emv</groupId>
    <artifactId>kafka-spring-boot-starter</artifactId>
</dependency>
```

(la version la resuelve `platform-bom`).
