# Changelog

## [2.0.0] - 2026-09-06

### Added
- Port completo a Spring Boot 4.1.1 / Java 25 de patrones de Spring Cloud Config.
- `ConfigRefreshSupport`: Bean helper para resolver propiedades defensivamente desde `Environment`.
- Listener de `EnvironmentChangeEvent` para loguear cambios de propiedades del Config Server.
- Soporte para `@RefreshScope` con condicionales automáticos.
- Tests con `WebApplicationContextRunner` para verificar condicionales.

### Changed
- Dependencia `spring-cloud-starter-config` → `optional=true` (@ConditionalOnClass sobre RefreshScope).
- Prefijo de properties: `app.infra.config` (unificado).
- Patrón defensivo basado en `spring-openapi-starter` para resolver propiedades antes de que Config Server inyecte valores.

### Notes
- El starter NO agrega `@RefreshScope` automáticamente — es responsabilidad del consumidor.
- ConfigRefreshSupport es útil cuando `@ConfigurationProperties` se bindea tempranamente con valores por defecto.
