# Changelog

Formato basado en [Keep a Changelog](https://keepachangelog.com/es-ES/1.0.0/).

## [2.22.1] - 2026-12-17

### Fixed

- El sink Rabbit del outbox se registra con el `RabbitTemplate` de Spring Boot (#84).

## [2.19.0] - 2026-12-16

### Added

- `RabbitConfirmsCheck`: falla al arrancar si faltan `spring.rabbitmq.publisher-confirm-type=correlated`, `publisher-returns=true` o `template.mandatory=true`.
- Prueba de integracion contra RabbitMQ real (exchange sin binding, con binding).

### Fixed

- `RabbitOutboxSink` con `wait-for-confirms`: ya no marca como enviado un mensaje sin ruta. Publica con `CorrelationData`, espera el ack y falla si el broker devuelve el mensaje (exchange sin binding da ack igual) o lo rechaza (nack). El relay lo deja pendiente y reintenta.

## [2.18.0] - 2026-12-14

### Changed

- La autoconfiguracion declara `beforeName = OutboxAutoConfiguration`: el outbox ya no nombra a los brokers para ordenarse.

## [2.15.0] - 2026-12-13

### Added
- `RabbitOutboxSink` (exchange + routing key, confirms opcionales) con `app.infra.jms.rabbit.outbox.enabled=true`.

## [2.0.0] - 2026-09-06

### Added
- `IbmMqAutoConfiguration` con `IdempotentJmsMessageSupport` (rama IBM MQ / JMS).
- `RabbitAutoConfiguration` con `IdempotentRabbitMessageSupport` (rama RabbitMQ / AMQP).
- Ambas ramas condicionales e independientes: cada una se habilita solo cuando su respectivo
  starter esta en el classpath y su propiedad `enabled` es `true`.
- Properties `app.infra.jms.*` con configuracion de IBM MQ y RabbitMQ.
