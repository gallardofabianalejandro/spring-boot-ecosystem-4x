# ADR-006: `RestTemplate` prohibido; clientes salientes con `@HttpExchange` sobre `RestClient`

**Estado:** ACCEPTED
**Fecha:** 2026-11-25
**Autores:** Usuario + Claude Code
**Contexto:** servicios generados con `microservice-hexagonal-archetype` (Spring Boot 4.2 / Spring Framework 7) y starters.

## Contexto y problema

Spring Framework 7.1 marca `RestTemplate` como `@Deprecated` (verificado en `spring-web-7.1.0.jar`; en 7.0.10 no lo está).
El reemplazo oficial es `RestClient` (síncrono, API fluida) y, encima, interfaces declarativas `@HttpExchange`.
Hasta ahora ninguna regla lo impedía: solo lo frenaba, de forma indirecta, `Taikai.noUsageOfDeprecatedAPIs()`, que no
dice qué usar en su lugar y depende de que el framework mantenga la anotación.

## Decisión

1. Todo cliente HTTP saliente es una interfaz `@HttpExchange` sobre el `RestClient` que aporta `httpclient-spring-boot-starter`
   (correlation-id y timeouts centralizados). Para llamadas puntuales se admite `RestClient` directo.
2. `RestTemplate`, `RestTemplateBuilder` y `RestTemplateCustomizer` no se usan en código de producción.
3. Se hace cumplir con una regla ArchUnit explícita (`noRestTemplate`) en el `ArchitectureTest` del archetype, y se documenta
   en el `CLAUDE.md` del servicio, el skill `spring-boot-hexagonal`, el README del starter y el agente `platform-architect`.

## Consecuencias

- Un servicio nuevo falla en `mvn verify` si usa `RestTemplate`, aunque cambie la deprecación del framework.
- Los servicios ya generados no se actualizan solos: agregar la regla a su `ArchitectureTest` al migrar el archetype.
- `TestRestTemplate` en tests no se cubre (el test analiza solo clases de producción).
