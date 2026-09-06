# Changelog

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
