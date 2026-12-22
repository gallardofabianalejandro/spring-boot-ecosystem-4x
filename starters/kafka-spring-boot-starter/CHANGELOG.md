# Changelog

Formato basado en [Keep a Changelog](https://keepachangelog.com/es-ES/1.0.0/).

## [2.28.0] - 2026-12-22

### Fixed

- Un mensaje cuya clave esta en curso ya no se confirma: el template lanza `RequestInProgressException` y el error handler por defecto lo reintenta cada 10 s sin mandarlo a la DLT. Antes, si quien lo procesaba caia, el mensaje se perdia. Con un `CommonErrorHandler` propio, tratar esa excepcion igual.

## [2.19.0] - 2026-12-16

### Changed

- Ajuste menor junto al sink Rabbit verificable y el Inbox transaccional del release (#80).

## [2.18.0] - 2026-12-14

### Changed

- La autoconfiguracion declara `beforeName = OutboxAutoConfiguration`: el outbox ya no nombra a los brokers para ordenarse.

## [2.15.0] - 2026-12-13

### Added
- `AbstractJsonKafkaListener<T>`: listener idempotente de eventos JSON; un JSON invalido falla con `ConversionException` (no se reintenta, va al dead-letter).
- `DefaultErrorHandler` por defecto (4 reintentos a 1 s y dead-letter si esta configurado); se puede reemplazar definiendo un `CommonErrorHandler`.

## [2.14.0] - 2026-12-13

### Added
- `KafkaOutboxSink`: publica el outbox como CloudEvents binario (`ce_*`) con `app.infra.kafka.outbox.enabled=true`; ya no es una propiedad reservada.

## [2.1.0] - 2026-09-13

### Added
- `AbstractIdempotentKafkaListener<T>`: clase base (template method) que resuelve el
  boilerplate que hoy se repite en cada listener — clave determinística, `tryAcquire`,
  deserialización, `markCompleted`, MDC, ack y `release` + rethrow ante error. La subclase
  solo implementa `handle(T, ConsumerRecord)` y `payloadType()`. Ganchos opcionales:
  `businessKey`, `idempotencyTtl`, `deserialize`, `onDuplicate`, `onFailure`.
  Misma forma que `AbstractIdempotentPubsubListener<T>` del starter de Pub/Sub.
- `IdempotentKafkaListenerSupport`: overloads `keyOf(String)` y
  `shouldProcess(store, String[, ttl])` para una clave de negocio (no la coordenada del
  broker), espejo de los que ya tenía `IdempotentPubsubAckSupport`. Es lo que usa el
  template cuando la subclase sobreescribe `businessKey(...)`.
- Tests de `AbstractIdempotentKafkaListener` (caso feliz, duplicado, fallo de `handle`,
  clave de negocio, TTL custom, sin `Acknowledgment`, tipo de payload incorrecto,
  tombstone, MDC poblado y restaurado, correlation-id del header) y primer test de
  `IdempotentKafkaListenerSupport`.

### Notes
- La clase base no es un bean: la extiende el listener del servicio. El método anotado con
  `@KafkaListener` queda en la subclase — topic, `groupId` y `containerFactory` son decisión
  del servicio, no de la plataforma.
- El patrón manual (inyectar el support y escribir el flujo a mano) sigue soportado y
  documentado en el README para ack fuera de orden, batch listeners y control fino.
- Requiere `core-spring-boot-starter` 2.1.0 por las claves de MDC de mensajería.

## [2.0.0] - 2026-09-06

### Added
- `KafkaAutoConfiguration` con `IdempotentKafkaListenerSupport` (helper utilitario,
  no un aspecto) sobre topic+partition+offset.
- `DeadLetterPublishingRecoverer` condicional a `KafkaTemplate` y `dead-letter.enabled`.
- Properties `app.infra.kafka.*` con soporte de outbox (reservado) y dead-letter.
