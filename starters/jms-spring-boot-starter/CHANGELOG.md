# Changelog

Formato basado en [Keep a Changelog](https://keepachangelog.com/es-ES/1.0.0/).

## [Unreleased]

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
