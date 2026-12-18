# Changelog

## [2.25.0] - 2026-12-18

### Added

- `SecurityExceptionHandler` (solo con Spring Security en el classpath): `AccessDeniedException` -> 403 `FORBIDDEN` y `AuthenticationException` -> 401 `UNAUTHORIZED` cuando se lanzan dentro del controller (por ejemplo por `@PreAuthorize`). Antes caian en el catch-all y se respondian como 500.

## [2.18.0] - 2026-12-14

### Added

- `MissingIdempotencyKeyException` (falta el header de `@Idempotent`) -> 400 `IDEMPOTENCY_KEY_MISSING` en `GlobalExceptionHandler`, `CommonErrorCodes` y `DomainErrorCatalog`.
- Excepciones de idempotencia del core: `IdempotencyConflictException` -> 422 `IDEMPOTENCY_KEY_REUSED`, `RequestInProgressException` -> 409 `REQUEST_IN_PROGRESS` con `Retry-After`; en `GlobalExceptionHandler`, `CommonErrorCodes` y `DomainErrorCatalog` (antes caian en 500).

## [2.17.0] - 2026-12-13

### Added

- `DomainErrorCatalog` (`com.nacionservicios.emv.errorhandling.catalog`): tabla unica excepcion de dominio -> code, status HTTP y codigo gRPC (enum `GrpcCode`, sin grpc-java), para REST, GraphQL y gRPC.

## [2.0.0] - 2026-09-06

### Added
- Port completo a Spring Boot 4.1.1 / Java 25 desde `exception-handling-spring-boot-starter` 3.x.

### Fixed
- `Tracer` ya no se inyecta por field opcional — `ObjectProvider<Tracer>` en constructor.
- Se agregó `@ConditionalOnWebApplication` y `@ConditionalOnProperty` (antes se activaba siempre).
- Se eliminó `ExceptionHandlingStarterConfiguration` (código muerto).

### Changed
- Prefijo de properties `app.exception` → `app.infra.errors`.
