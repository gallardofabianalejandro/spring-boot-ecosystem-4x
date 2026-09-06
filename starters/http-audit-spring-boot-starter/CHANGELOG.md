# Changelog

Formato basado en [Keep a Changelog](https://keepachangelog.com/es-ES/1.0.0/).

## [2.0.0] - 2026-09-06

### Added
- Port completo a Spring Boot 4.1.1 / Java 25 desde `custom-http-audit-starter` 3.x,
  consolidando los 3 modulos originales (`core`, `autoconfigure`, agregador) en uno solo.

### Fixed
- `@ConditionalOnMissingBean(RequestAuditFilter.class)` agregado al bean del filtro (faltaba en el 3.x).
- Text block del log de `RequestAuditFilter` con `\n` final removido.

### Changed
- `AuditProperties` migro a record con `@DefaultValue` del binder (antes simulaba defaults con constructores extra).
- Prefijo de properties `company.audit` -> `app.infra.httpaudit`.
