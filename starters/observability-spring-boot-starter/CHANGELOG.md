# Changelog

Formato basado en [Keep a Changelog](https://keepachangelog.com/es-ES/1.0.0/).

## [2.0.0] - 2026-09-06

### Added
- Primera version del starter de observabilidad Boot 4 / Java 25.
- `MeterRegistryCustomizer<MeterRegistry>` que tagea todas las metricas con `application`.
- Fragment `logback-platform-defaults.xml` con appender JSON via `LogstashEncoder`.
- OpenTelemetry y actuator como dependencias optional + `@ConditionalOnClass`.
