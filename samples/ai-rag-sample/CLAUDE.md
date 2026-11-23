# ai-rag-sample

Servicio generado con `microservice-hexagonal-archetype` (Spring Boot 4.2 / Java 25). Capacidades: `core,errors,observability,openapi,persistence,resilience,ai,vectorstore,rag,decision` (ver `.platform.json`).

## Comandos
- `task test` formatea y corre todo - `task run` levanta con perfil `local` + `compose.yml`
- `task format` Spotless - `task build_image` / `task push_image` (`IMAGE_NAME` configurable)

## Reglas (las hace cumplir `ArchitectureTest`)
- Hexagonal: `domain` no depende de `application`/`infrastructure`/`api` ni de Spring, Lombok o JPA; `application` solo de `domain`.
- Constructor injection (nunca `@Autowired` en campos), DTOs como records, `@ConfigurationProperties` con record (no `@Value`).
- Sin `System.out.println` (SLF4J), sin excepciones genericas, sin `Thread.sleep` en tests (Awaitility).
- Versiones de starters siempre desde `platform-bom`, nunca a mano.
- TDD: test rojo primero para todo codigo de produccion nuevo.
- Commits: `tipo(scope): descripcion` con tipos feat|fix|refactor|test|docs|chore|perf.
