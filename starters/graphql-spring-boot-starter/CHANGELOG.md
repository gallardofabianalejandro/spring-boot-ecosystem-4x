# Changelog

## [2.17.0] - 2026-12-13

### Added

- `DomainExceptionResolver` (errores de dominio -> `extensions.code`, resto -> error interno generico con correlation-id).
- Limites de profundidad (`max-depth`, 10) y complejidad (`max-complexity`, 200).
- `ProductionDefaultsEnvironmentPostProcessor`: introspeccion y GraphiQL apagados con perfil production/prod salvo `introspection-in-production=true`.
- `CorrelationIdWebInterceptor`: `X-Request-ID` en contexto GraphQL, MDC y header de respuesta.
