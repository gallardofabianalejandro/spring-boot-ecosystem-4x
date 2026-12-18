# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [2.17.0] - 2026-12-13

### Added

- `JwtServerInterceptor`: valida el Bearer de `authorization` con el `JwtDecoder` existente, exime
  métodos configurables y exige scopes por servicio o método; `GrpcCallerContext` y `GrpcAuthentication`.
- `ErrorMappingServerInterceptor` y `DomainErrorMapping`: excepción de dominio a `Status` + `ErrorInfo`;
  mapeo por defecto sobre `BaseDomainException`.
- `IdempotencyKeyServerInterceptor` y `GrpcIdempotency` para la metadata `idempotency-key`.
- `GrpcClientInterceptor`, `GrpcClientProperties` y `GrpcChannelRegistry`: x-request-id, token, deadline por
  defecto y retry de `UNAVAILABLE` por canal nombrado.
- Propiedades `app.infra.grpc.{idempotency-enabled,auth.*,errors.*,client.*}`.
- Dependencias optional: `grpc-protobuf`, resource server de Spring Security, `error-handling-spring-boot-starter`.

## [2.1.0] - 2026-09-13

### Added
- El bean `MdcPropagatingServerInterceptor` se registra con
  `@GlobalServerInterceptor` (`org.springframework.grpc.server`) y `@Order(-100)`:
  la auto-configuración nativa de gRPC de Boot 4.1 lo aplica sola a todos los
  servicios, por delante del `ObservationGrpcServerInterceptor` de Boot
  (`@Order(0)`). Ver `docs/adr/ADR-002-grpc-global-interceptor.md`.
- Dependencia optional `org.springframework.grpc:spring-grpc-core` (versión del
  BOM de Boot 4.1.1) para la anotación.
- Generación de correlation-id cuando la metadata no lo trae — paridad con
  `MdcCorrelationIdFilter` del core starter.
- Tests de comportamiento del interceptor (sanitizado, generación, restauración
  de MDC en `onComplete`/`onCancel`) y test con `FilteredClassLoader` que prueba
  que el starter sigue arrancando sin Spring gRPC en el classpath.

### Changed
- Cambio de contrato de uso: el consumidor ya no necesita cablear el interceptor
  a mano si usa el servidor gRPC nativo de Boot 4.1. El cableado manual sigue
  soportado para servidores gRPC construidos a mano.
- La clave de metadata deriva de `AppConstants.CORRELATION_ID_HEADER` en lugar
  del literal `"x-request-id"` — una sola fuente de verdad con el core starter.

### Fixed
- `app.infra.grpc.mdc-propagation-enabled` era letra muerta: estaba documentada
  y se inyectaba, pero no condicionaba nada. Ahora apaga el bean.
- El correlation-id entrante no se sanitizaba con
  `AppConstants.CORRELATION_ID_SANITIZE_REGEX` — vector de inyección en logs
  desde un cliente gRPC.

## [2.0.0] - 2026-09-06

### Added
- Initial release for Spring Boot 4 / Java 25
- MdcPropagatingServerInterceptor for gRPC server-side correlation-id propagation
- Reads `x-request-id` metadata from gRPC requests and puts it in MDC
- Automatic MDC context restoration on RPC completion or cancellation
- GrpcPlatformProperties for configuration
- ApplicationContextRunner tests for Spring Boot autoconfiguration

### Changed
- (First release)

### Fixed
- (No fixes)

### Removed
- (No removals)
