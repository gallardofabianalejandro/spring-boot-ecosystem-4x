#set( $symbol_pound = '#' )
${symbol_pound} ${artifactId}

Servicio generado con `microservice-hexagonal-archetype` (Spring Boot 4.2 / Java 25). Capacidades: `${capabilities}` (ver `.platform.json`).

${symbol_pound}${symbol_pound} Comandos
- `task test` formatea y corre todo - `task run` levanta con perfil `local` + `compose.yml`
- `task format` Spotless - `task build_image` / `task push_image` (`IMAGE_NAME` configurable)

${symbol_pound}${symbol_pound} Reglas (las hace cumplir `ArchitectureTest`)
- Hexagonal: `domain` no depende de `application`/`infrastructure`/`api` ni de Spring, Lombok o JPA; `application` solo de `domain`.
- Constructor injection (nunca `@Autowired` en campos), DTOs como records, `@ConfigurationProperties` con record (no `@Value`).
- Sin `System.out.println` (SLF4J), sin excepciones genericas, sin `Thread.sleep` en tests (Awaitility).
- Clientes HTTP salientes: interfaz `@HttpExchange` sobre el `RestClient` del starter `httpclient`; **`RestTemplate` prohibido** (ADR-006).
- Versiones de starters siempre desde `platform-bom`, nunca a mano.
- TDD: test rojo primero para todo codigo de produccion nuevo.
- Commits: `tipo(scope): descripcion` con tipos feat|fix|refactor|test|docs|chore|perf.

#if( $capabilities.contains("modules") )
${symbol_pound}${symbol_pound} Modulos
- Cada subpaquete del base es un modulo de negocio con sus capas; `shared` es transversal y sin logica de negocio.
- Un modulo no usa clases internas de otro ni lee sus tablas; agregados referenciados por ID; eventos entre modulos.
- CRUD simple: `task new_entity -- Curso titulo:String --module=cursos`. Con reglas: `new_module`, `new_aggregate`,
  `new_usecase`, `new_event`. Generar el esqueleto siempre con la task, nunca a mano.

#end
${symbol_pound}${symbol_pound} Criterio detras de las reglas
Skill `.claude/skills/spring-boot-hexagonal`: estrategia de testing, donde va cada clase y reglas de persistencia.
