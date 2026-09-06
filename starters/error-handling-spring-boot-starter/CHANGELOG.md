# Changelog

## [2.0.0] - 2026-09-06

### Added
- Port completo a Spring Boot 4.1.1 / Java 25 desde `exception-handling-spring-boot-starter` 3.x.

### Fixed
- `Tracer` ya no se inyecta por field opcional — `ObjectProvider<Tracer>` en constructor.
- Se agregó `@ConditionalOnWebApplication` y `@ConditionalOnProperty` (antes se activaba siempre).
- Se eliminó `ExceptionHandlingStarterConfiguration` (código muerto).

### Changed
- Prefijo de properties `app.exception` → `app.infra.errors`.
