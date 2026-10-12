# Changelog

Formato basado en [Keep a Changelog](https://keepachangelog.com/es-ES/1.0.0/).

## [2.1.0] - 2026-09-13

### Added
- `StructuredLoggingEnvironmentPostProcessor`: agrega el campo de plataforma
  `application` (desde `spring.application.name`) al JSON del logging
  estructurado nativo de Boot, solo cuando el consumidor ya activo
  `logging.structured.format.console` o `.file`. Se agrega con `addLast`, asi que
  un valor propio del servicio siempre gana.

### Removed
- Fragment `logback-platform-defaults.xml` y dependencia
  `net.logstash.logback:logstash-logback-encoder`. Boot 4 emite JSON nativo con
  `logging.structured.format.console=logstash`, incluyendo MDC completo plano --
  la dependencia externa y el `<include>` manual en el `logback-spring.xml` del
  consumidor dejaron de tener razon de ser. Ver
  `docs/adr/ADR-003-native-structured-logging.md` y la seccion "Migracion" del
  README.
- Property `logstash-logback-encoder.version` de `platform-parent`.

## [2.0.0] - 2026-09-06

### Added
- Primera version del starter de observabilidad Boot 4 / Java 25.
- `MeterRegistryCustomizer<MeterRegistry>` que tagea todas las metricas con `application`.
- Fragment `logback-platform-defaults.xml` con appender JSON via `LogstashEncoder`.
- OpenTelemetry y actuator como dependencias optional + `@ConditionalOnClass`.
