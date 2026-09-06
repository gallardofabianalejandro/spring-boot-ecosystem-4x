# Changelog

Formato basado en [Keep a Changelog](https://keepachangelog.com/es-ES/1.0.0/).

## [2.0.0] - 2026-09-06

### Added
- Port completo a Spring Boot 4.1.1 / Java 25 desde `spring-openapi-starter` 3.x (1.0.7).
- Implementacion real de `servers`, `tags` y `security` (apiKey) en el bean `OpenAPI` --
  en el 3.x estaban declarados en las properties pero nunca se aplicaban.
- `ApiAnnotations` portado tal cual (9 anotaciones compuestas).

### Changed
- `ApiDocProperties` migro de POJO mutable a record con nested records
  (`Contact`, `Security`, `ApiKey`, `Server`, `Tag`) y `@DefaultValue` del binder.
- El listener de `EnvironmentChangeEvent` se separo a `OpenApiRefreshAutoConfiguration`,
  condicionada aparte sobre `EnvironmentChangeEvent` + `OpenAPIService`.
- `spring-cloud-starter` paso a `optional=true` + `@ConditionalOnClass` (en el 3.x era obligatoria).

### Fixed
- Se preserva el patron de fallback a `Environment.getProperty(...)` cuando el
  binding trae el default (Config Server aun no inyecto valores) -- ver el
  historial completo en el CHANGELOG de `spring-openapi-starter` 3.x (1.0.1-1.0.7).
