# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [2.24.0] - 2026-12-18

### Added

- Regla `HexagonalRules.cacheableDeclaresExplicitKey`: todo metodo con `@Cacheable` debe declarar `key` o `keyGenerator` explicitos (no la clave por defecto de todos los parametros).

## [2.15.0] - 2026-12-13

### Added

- `KafkaTestSupport` (`consumerFor`, `awaitRecords`, `header`) para probar mensajeria con Kafka real; `kafka-clients` opcional.

## [2.2.0] - 2026-11-24

### Changed (breaking)

- Testcontainers 2.x (gestionado por el BOM de Spring Boot). `PlatformPostgresContainer` ahora extiende `org.testcontainers.postgresql.PostgreSQLContainer`, que ya no es generica: `PostgreSQLContainer<?>` pasa a `PostgreSQLContainer`.
- Artefactos renombrados: `junit-jupiter` -> `testcontainers-junit-jupiter`, `postgresql` -> `testcontainers-postgresql`.

## [2.0.0] - 2026-09-06

### Added

- Initial release for Spring Boot 4.x ecosystem
- `PlatformPostgresContainer`: PostgreSQL 16 Alpine container for integration testing via Testcontainers
- `AutoConfigurationTestSupport`: Utilities for testing Spring Boot auto-configuration properties
- Testcontainers integration for database-backed integration testing
- JUnit 5 integration for Testcontainers
