# Changelog

## [2.0.0] - 2026-09-06

### Added
- Port completo a Spring Boot 4.1.1 / Java 25 desde patrones de reconciliation_reporting_svc y TheOneReconcilliator.
- Starter de autenticación por API-Key con filtro servlet.
- Soporte para exclusión de rutas (Swagger UI, actuator, etc).
- Configuración via `@ConfigurationProperties` con defaults sensatos.
- Tests con `WebApplicationContextRunner` para verificar condicionales.

### Changed
- Consolidación en patrón único: `@ConfigurationProperties` (antes: reconciliation_reporting_svc lo usaba bien, TheOneReconcilliator usaba @Value — descartado).
- Prefijo de properties: `nacion-servicios.security` → `app.infra.security`.
- Header API-Key personalizable via `headerName` (por defecto `X-API-Key`).
- Dependencia `spring-boot-starter-security` → `optional=true` (@ConditionalOnClass).

### Fixed
- Eliminación de Lombok del código (ya presente en pom como optional transitivo via core-starter).
