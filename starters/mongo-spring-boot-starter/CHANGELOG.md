# Changelog

## [2.21.0] - 2026-12-17

### Added

- Adaptador Mongo de `ReadModelRepository` con proyeccion versionada (#82).

## [2.0.0] - 2026-09-06

### Added
- Initial release of mongo-spring-boot-starter
- `BaseDocument` abstract class with audit fields (createdBy, createdAt, lastModifiedBy, lastModifiedAt)
- `MongoPlatformProperties` record for configuration
- `MongoAutoConfiguration` with conditional auditing support
- `AuditorAware` bean that injects application name from `spring.application.name`
- Configuration metadata for IDE support
- Tests with `ApplicationContextRunner` pattern
- Marker subclass pattern test for custom `AuditorAware` beans
