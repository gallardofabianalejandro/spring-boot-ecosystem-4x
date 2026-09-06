# kafka-spring-boot-starter

Autoconfiguracion de Apache Kafka para el ecosistema `spring-boot-ecosystem-4x`.

## Que expone

| Bean | Condicion | Reemplazable |
|---|---|---|
| `IdempotentKafkaListenerSupport` | `ConsumerRecord` en classpath (via `spring-boot-starter-kafka`) | si, `@ConditionalOnMissingBean` |
| `DeadLetterPublishingRecoverer` | hay un `KafkaTemplate` en contexto + `app.infra.kafka.dead-letter.enabled=true` | si, `@ConditionalOnMissingBean` |

## Properties (`app.infra.kafka.*`)

| Property | Tipo | Default | Descripcion |
|---|---|---|---|
| `app.infra.kafka.enabled` | boolean | `true` | Apaga todo el starter |
| `app.infra.kafka.outbox.enabled` | boolean | `false` | Reservado para el patron outbox |
| `app.infra.kafka.dead-letter.enabled` | boolean | `true` | Registra el `DeadLetterPublishingRecoverer` |
| `app.infra.kafka.dead-letter.suffix` | String | `-dlq` | Sufijo del topico de dead-letter |

## Idempotencia y ack manual

Regla dura del proyecto: nunca hacer ack hasta confirmar el procesamiento completo. El
listener debe usar `AckMode.MANUAL` y consultar `IdempotentKafkaListenerSupport` antes de
procesar:

```yaml
spring:
  kafka:
    consumer:
      enable-auto-commit: false
    listener:
      ack-mode: manual
```

```java
@KafkaListener(topics = "pagos", groupId = "reconciliation")
public void onMessage(ConsumerRecord<String, String> record, Acknowledgment ack) {
    if (!idempotentKafkaListenerSupport.shouldProcess(idempotencyStore, record)) {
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
ya confirmado.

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
