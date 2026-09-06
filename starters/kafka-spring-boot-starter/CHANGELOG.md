# Changelog

Formato basado en [Keep a Changelog](https://keepachangelog.com/es-ES/1.0.0/).

## [2.0.0] - 2026-09-06

### Added
- `KafkaAutoConfiguration` con `IdempotentKafkaListenerSupport` (helper utilitario,
  no un aspecto) sobre topic+partition+offset.
- `DeadLetterPublishingRecoverer` condicional a `KafkaTemplate` y `dead-letter.enabled`.
- Properties `app.infra.kafka.*` con soporte de outbox (reservado) y dead-letter.
