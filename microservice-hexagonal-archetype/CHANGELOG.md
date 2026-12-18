# Changelog

## [Sin publicar]

### Added
- Capacidades `jobs` y `webhook`: dependencia del starter, migraciones `V6__create_jobs_table.sql` y `V7__create_webhook_tables.sql`, propiedades en `application.yml` y seccion en el README generado. Reglas: requieren `persistence` y no se combinan con `module-schemas` (groovy, `conflictsWith` del catalogo y tests).

## [Unreleased]

### Added
- Se restaura `CacheIsolationIntegrationTest` (capacidad `redis`): era intermitente por las escrituras en segundo plano de Spring Data Redis 4.x, resuelto en el starter con `immediate-writes`.

### Added
- Capacidad `graphql`: `graphql-spring-boot-starter` + `spring-boot-starter-graphql`, `application.yml` con `spring.graphql.*` y
  `app.infra.graphql.*` (introspeccion y GraphiQL apagados en `production`), `api/graphql` con `package-info` y un
  `schema.graphqls` minimo. Con `includeSample=true`: `SampleItemGraphQlController` (consultas `sampleItems` y `sampleItem`,
  mutacion `createSampleItem`) sobre los mismos puertos de entrada que REST, y tests con `GraphQlTester` (ok, errores de
  dominio con `extensions.code`, validacion, 401 con `jwt-auth`/`oidc-auth`).
- Capacidad `grpc`: `grpc-spring-boot-starter` + `spring-boot-starter-grpc-server`, `protobuf-maven-plugin` (el `.proto` genera
  mensajes y stubs en el build, paquete `<package>.proto`), puerto `GRPC_PORT` (9090) y `app.infra.grpc.*`, puerto expuesto en
  `Dockerfile` y `Service`. Con `includeSample=true`: `sample_item.proto`, `SampleItemGrpcService` sobre los mismos puertos
  de entrada que REST y test en proceso (error de dominio a `Status` + `ErrorInfo`, sin token `UNAUTHENTICATED`). Sin ejemplo:
  `ping.proto` minimo.
- Con `grpc` + `jwt-auth`: `GrpcJwtDecoderConfig` expone el access token propio como `JwtDecoder` para el interceptor gRPC.
- README generado: secciones GraphQL, gRPC y "Cliente REST o gRPC por configuracion".
- Reglas: `graphql` y `grpc` se combinan entre si y con REST, `jwt-*`, `security`, `persistence`, `outbox` y `spa`; no con `web-ui`
  salvo `web-ui-hybrid` (mensaje en el groovy, `conflictsUnless` en el catalogo y tests en `capability_rules`).
  `capability_rules.grpc_warning` avisa cuando gRPC queda sin autenticacion.

- Capacidad `saga`: `saga-spring-boot-starter`, migracion `V5__create_saga_tables.sql` (tablas del starter) y propiedades
  `app.infra.saga.*` en `application.yml`. Con `includeSample=true`: `SampleItemSagaConfig` (saga de 2 pasos sobre `SampleItem`
  con una compensacion) y `SampleItemSagaIntegrationTest` (camino feliz, compensacion e idempotencia por `businessKey` contra
  PostgreSQL con Testcontainers). Sin ejemplo: solo dependencia, migracion y propiedades.
- Reglas: `saga` requiere `persistence`, se combina con `outbox` + `kafka`/`jms` y no con `module-schemas` (mensaje en el groovy,
  `conflictsWith` en el catalogo y tests en `capability_rules`). README generado: seccion Saga.

### Changed
- `JwtSecurityConfig` y `OidcSecurityConfig` (con `spa`) protegen tambien `/graphql`; en `web-ui-hybrid` la cadena JWT cubre `/graphql`.
- `SampleItemRequest.description` es `@Nullable` (el adaptador gRPC lo arma desde un campo opcional).
- `ArchitectureTest`, `NullMarkedPackagesTest` y Taikai no analizan `<package>.proto` (codigo generado por protoc).
