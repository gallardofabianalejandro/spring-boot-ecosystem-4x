# Changelog

Formato basado en [Keep a Changelog](https://keepachangelog.com/es-ES/1.0.0/).

## [2.28.0] - 2026-12-22

### Fixed

- Un mensaje cuya clave esta en curso recibe `nack()` en lugar de `ack()`. Antes, si quien lo procesaba caia, el mensaje se perdia. Con dead-letter en la suscripcion, cada reentrega cuenta como intento.

## [2.18.0] - 2026-12-14

### Changed

- La autoconfiguracion declara `beforeName = OutboxAutoConfiguration`: el outbox ya no nombra a los brokers para ordenarse.

## [2.15.0] - 2026-12-13

### Added
### Fixed
- `AbstractIdempotentPubsubListener.businessKey` usa el atributo `ce_id` por defecto: un reenvio del outbox ya no se procesa dos veces (sin `ce_id` sigue el `messageId`).

### Added
- `PubsubOutboxSink` (topic, atributos `ce_*`) con `app.infra.pubsub.outbox.enabled=true`.

## [2.2.0] - 2026-09-13

### Added
- `AbstractIdempotentPubsubListener<T>`: clase base (template method) que resuelve el
  boilerplate que hoy se repite en cada listener — clave determinística, `tryAcquire`,
  deserialización, `markCompleted`, MDC, ack/nack y `release` + rethrow ante error. La
  subclase solo implementa `handle(T, BasicAcknowledgeablePubsubMessage)` y `payloadType()`.
  Ganchos opcionales: `businessKey`, `idempotencyTtl`, `deserialize`, `onDuplicate`,
  `onFailure`. Misma forma que `AbstractIdempotentKafkaListener<T>` del starter de Kafka.
- La clase base implementa `Consumer<BasicAcknowledgeablePubsubMessage>`, la firma que espera
  `PubSubTemplate.subscribe(...)`: el listener se suscribe sin adaptador intermedio.
- Tests de `AbstractIdempotentPubsubListener` (caso feliz, duplicado, fallo de `handle`,
  clave de negocio, TTL custom, uso como `Consumer`, payload no convertible, MDC poblado y
  restaurado, correlation-id del atributo).

### Notes
- La clase base no es un bean: la extiende el listener del servicio.
- La deserialización usa el `PubSubMessageConverter` recibido por constructor; el default
  (`SimplePubSubMessageConverter`) solo resuelve `String` / `byte[]` / `ByteString`. Para
  POJOs, registrar un `JacksonPubSubMessageConverter` — el starter no lo hace para no
  imponer Jackson a quien consume bytes crudos.
- El patrón manual (API de instancia y API estática del support) sigue soportado y
  documentado en el README para ack fuera de orden, lote y control fino.
- Requiere `core-spring-boot-starter` 2.1.0 por las claves de MDC de mensajería.

## [2.1.0] - 2026-09-13

### Added
- `IdempotentPubsubAckSupport` se registra como bean con `@ConditionalOnMissingBean`,
  espejo de `IdempotentKafkaListenerSupport`. API de instancia nueva:
  `shouldProcess(store, message[, ttl])`, `shouldProcess(store, messageId[, ttl])` y
  `keyOf(...)`.
- `PubsubDeadLetterPublisher`: dead-letter del lado de la aplicación sobre
  `PubSubTemplate`, condicional a `PubSubTemplate` en contexto y a
  `app.infra.pubsub.dead-letter.enabled`. Re-publica el payload original con atributos de
  diagnóstico (`x-dead-letter-*`), filtra atributos reservados `goog` y expone el contador
  de entregas del broker (`deliveryAttempt` / `exhausted`).
- Properties `app.infra.pubsub.dead-letter.*` (`enabled`, `suffix`,
  `max-delivery-attempts`, `topic`) con su metadata.
- Tests de `PubsubDeadLetterPublisher` y de la API de instancia de
  `IdempotentPubsubAckSupport`; el test de autoconfig cubre presencia de beans, back-off
  ante bean del usuario y apagado por property.

### Fixed
- `PubsubAutoConfiguration` ahora sí declara `@ConditionalOnClass(PubSubTemplate.class)`.
  El README y el CHANGELOG 2.0.0 ya lo documentaban, pero el código no lo tenía: el starter
  no era inerte sin `spring-cloud-gcp-starter-pubsub` (punto 4 de `docs/STARTER_CONTRACT.md`).
- `@AutoConfiguration(afterName = "...GcpPubSubAutoConfiguration")` para que el
  `PubSubTemplate` de Spring Cloud GCP ya esté registrado al evaluar el `@ConditionalOnBean`.

### Notes
- El `deadLetterPolicy` nativo de la subscription queda **fuera del starter** a propósito:
  `PubSubAdmin` no expone `updateSubscription` y la política exige bindings de IAM de
  administración. Se declara en Terraform / `gcloud` — ver el README.
- La API estática (`tryProcess` / `markCompleted`) se mantiene sin cambios de comportamiento.

## [2.0.0] - 2026-09-06

### Added
- Starter inicial para Google Cloud Pub/Sub con Boot 4.1.1 / Java 25.
- `PubsubPlatformProperties` record con `enabled` y `ackDeadline`.
- `IdempotentPubsubAckSupport` helper para soporte de idempotencia basado en `core-spring-boot-starter`.
- `PubsubAutoConfiguration` con `@ConditionalOnClass(PubSubTemplate.class)`.
- Auto-configuración solo se activa si `spring-cloud-gcp-starter-pubsub` está en el classpath.

### Notes
- El starter registra las propiedades pero NO proporciona beans de Pub/Sub (Spring Cloud GCP ya lo hace).
- IdempotentPubsubAckSupport debe usarse explícitamente en los listeners de Pub/Sub.
