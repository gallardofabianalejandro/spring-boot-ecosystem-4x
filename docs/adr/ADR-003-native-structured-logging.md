# ADR-003: Logging estructurado nativo de Boot 4 en vez de `logstash-logback-encoder`

**Estado:** ACCEPTED
**Fecha:** 2026-09-13
**Autores:** Usuario + Claude Code
**Contexto:** `observability-spring-boot-starter` (monorepo `spring-boot-ecosystem-4x`) — aplica a
cualquier starter o servicio del ecosistema que hoy dependa de `logback-spring.xml` para emitir JSON.

## Contexto y problema

La versión 2.0.0 de `observability-spring-boot-starter` aportaba un fragment
`logback-platform-defaults.xml` con un `LogstashEncoder` (`net.logstash.logback:logstash-logback-encoder`,
dependencia `optional`), que el consumidor tenía que incluir a mano en su propio `logback-spring.xml`
(`<include resource="logback-platform-defaults.xml"/>`). Ese patrón traía tres costos que dejaron de
tener sentido con Boot 4:

1. Una dependencia externa (`logstash-logback-encoder`) y su cadena transitiva de Jackson/Logback
   propia, quedando pinneada en `platform-parent` (`logstash-logback-encoder.version`) — exactamente el
   tipo de versión manual que el ecosistema evita apoyándose en el BOM.
2. Un archivo XML que el consumidor tenía que acordarse de incluir, sin que nada fallara si se olvidaba
   — el servicio simplemente loguearía texto plano en vez de JSON, sin error ni warning.
3. Boot 4 (desde 3.4, mantenido y ampliado en 4.x) trae logging estructurado nativo:
   `logging.structured.format.console=logstash|ecs|gelf` (o una clase propia), verificado abriendo
   `spring-boot-4.1.1.jar` → paquete `org.springframework.boot.logging.structured` — sin Logback XML,
   sin encoder externo, con el MDC completo emitido como campos de primer nivel del JSON.

Migrar tenía un único vacío real: el formato nativo de Boot no agrega ningún campo de identidad de la
plataforma (equivalente a lo que otros ecosistemas llaman `service.name`) — el consumidor tendría que
acordarse de agregar `logging.structured.json.add.application=${spring.application.name}` en cada
`application.yml`, perdiendo exactamente el tipo de "gratis por tener el starter" que este starter existe
para dar.

## Decisión

**Decidimos:**

1. Eliminar `logback-platform-defaults.xml`, la dependencia `logstash-logback-encoder` del starter y la
   property `logstash-logback-encoder.version` de `platform-parent` — el starter deja de tener ninguna
   dependencia de logging propia.
2. Agregar `StructuredLoggingEnvironmentPostProcessor` (`EnvironmentPostProcessor`, registrado vía
   `META-INF/spring.factories` — es el único mecanismo de extensión que Boot ofrece para este SPI,
   corre antes de que exista un `ApplicationContext`, así que no aplica el punto 2 del
   `STARTER_CONTRACT.md`, que es específico de `@AutoConfiguration`). Agrega
   `logging.structured.json.add.application=${spring.application.name:unknown}` como `MapPropertySource`
   de menor precedencia (`addLast`), y solo si el consumidor ya activó
   `logging.structured.format.console` o `.file`.
3. El post-processor es un no-op total si el consumidor no activó logging estructurado — tener el
   starter en el classpath no convierte a JSON los logs de consola de un desarrollador corriendo local.
4. Un valor propio de `logging.structured.json.add.application` en el `application.yml` del servicio
   sigue ganando siempre, por ser `addLast` (menor precedencia que cualquier property source de
   configuración estándar).

## Alternativas consideradas

### Opción A: `EnvironmentPostProcessor` que agrega el campo `application` como default de baja precedencia ← ELEGIDA
- **Pro:** cero dependencias nuevas, cero XML, el único gap real de la migración (el campo `application`)
  queda cubierto sin que el consumidor tenga que acordarse.
- **Pro:** completamente opt-in — no fuerza JSON en ningún entorno que no lo pidió explícitamente.
- **Contra:** usa `spring.factories`, el único SPI de Boot que todavía depende de ese archivo (no tiene
  equivalente en `AutoConfiguration.imports`, que es específico de `@AutoConfiguration`) — hay que
  documentar la excepción para que no se lea como incumplimiento del punto 2 del `STARTER_CONTRACT.md`.
- **Por qué elegida:** resuelve el único vacío real de la migración con la superficie de código mínima
  posible, sin reintroducir una dependencia externa por un solo campo.

### Opción B: No agregar nada, documentar que el consumidor debe agregar `application` a mano ← DESCARTADA
- **Pro:** starter más simple todavía, ni siquiera un `EnvironmentPostProcessor`.
- **Contra:** vuelve a poner en el consumidor una responsabilidad que el starter existe para centralizar
  — exactamente el problema que tenía el fragment de logback antes de que Boot ofreciera el mecanismo
  nativo.
- **Por qué descartada:** el costo de mantener 15 líneas de `EnvironmentPostProcessor` es menor que el
  costo de que un servicio productivo salga sin el campo `application` en sus logs por olvido.

### Opción C: `StructuredLoggingJsonMembersCustomizer<Object>` propio en vez de `EnvironmentPostProcessor` ← DESCARTADA
- **Pro:** mecanismo pensado explícitamente por Boot para este caso (agregar/transformar miembros del
  JSON), más "en el espíritu" de la API nueva que setear una property.
- **Contra:** requiere que el consumidor declare la clase en
  `logging.structured.json.customizer=...MiCustomizer` — vuelve a depender de que el consumidor
  configure algo a mano, el mismo problema que la Opción B con un nombre de property distinto.
- **Contra:** Boot no ofrece un mecanismo de auto-registro de customizers vía `AutoConfiguration.imports`
  ni `spring.factories` — el binding de `logging.structured.json.customizer` ocurre por nombre de clase
  leído directamente de la property, no por descubrimiento de beans, así que no hay forma de que el
  starter se auto-registre sin que el consumidor escriba esa property.
- **Por qué descartada:** el problema de fondo (que el consumidor tenga que acordarse de algo) es idéntico
  al de la Opción B, con más código.

## Consecuencias

### Positivas
- El starter deja de tener cualquier dependencia externa de logging — reduce superficie de CVEs y de
  versiones a mantener alineadas manualmente (el problema real que tenía `logstash-logback-encoder.version`
  fuera del BOM).
- `correlationId`, `tenantId`, `messageId`, `idempotencyKey` del core starter salen como campos de primer
  nivel del JSON sin ningún mapeo adicional — Boot vuelca el MDC completo y plano por default.
- El campo `application` queda cubierto para cualquier servicio que active logs estructurados, sin texto
  de README que dependa de que alguien lo lea antes de ir a producción.

### Negativas / trade-offs aceptados
- Cualquier servicio que ya estuviera en 2.0.0 con `logback-spring.xml` incluyendo el fragment eliminado
  necesita el paso de migración manual documentado en el README (borrar el include, agregar la property
  nativa) — no es un cambio transparente entre minor versions del starter, es un cambio de major de
  facto en el mecanismo de logging aunque el número de versión sea `2.1.0` (se documenta explícitamente
  como excepción en el CHANGELOG).
- El proyecto pasa a depender de que Boot mantenga estable el paquete
  `org.springframework.boot.logging.structured` y las properties `logging.structured.*` — superficie que
  hoy es nativa del framework pero más nueva que Logback, con menos releases de estabilidad probada.

### Neutras / a monitorear
- El uso de `spring.factories` (en vez de `AutoConfiguration.imports`) para este único componente queda
  como excepción documentada del `STARTER_CONTRACT.md` — si Boot agrega en el futuro un mecanismo de
  registro declarativo para `EnvironmentPostProcessor` equivalente al de `AutoConfiguration`, vale la
  pena migrar por consistencia, no porque el actual esté roto.

## Implementación

- [x] `logback-platform-defaults.xml` eliminado, sin reemplazo — Boot lo resuelve nativamente.
- [x] `net.logstash.logback:logstash-logback-encoder` y `logstash-logback-encoder.version` (starter y
      `platform-parent` respectivamente) eliminados.
- [x] `StructuredLoggingEnvironmentPostProcessor` implementado: no-op sin `logging.structured.format.*`,
      no-op con `app.infra.observability.enabled=false`, `addLast` para no pisar un valor del consumidor,
      idempotente ante múltiples invocaciones (no duplica el `PropertySource`).
- [x] Registrado en `META-INF/spring.factories` bajo `org.springframework.boot.EnvironmentPostProcessor`.
- [x] Tests: no-op sin formato estructurado, agrega el campo con `console` o con `file`, fallback a
      `unknown` sin `spring.application.name`, el valor del consumidor gana, no-op con el starter
      apagado, no duplica el `PropertySource` en invocaciones repetidas.
- [x] README con sección "Migración desde `logback-platform-defaults.xml` (versión 2.0.0)" con los tres
      pasos concretos para cualquier consumidor en 2.0.0.
- [ ] Barrer servicios ya generados por `microservice-hexagonal-archetype` en versiones anteriores que
      pudieran tener el `<include resource="logback-platform-defaults.xml"/>` copiado — no hay forma de
      detectarlo automáticamente desde este monorepo, queda como tarea de auditoría manual la próxima
      vez que se toque uno de esos servicios.
- Fecha de revisión: si Boot deja de considerar experimental/nuevo el paquete
  `org.springframework.boot.logging.structured`, o si aparece un mecanismo declarativo de registro para
  `EnvironmentPostProcessor` que reemplace `spring.factories`.

## Referencias
- `starters/observability-spring-boot-starter/src/main/java/com/nacionservicios/emv/observability/logging/StructuredLoggingEnvironmentPostProcessor.java`
- `starters/observability-spring-boot-starter/src/main/resources/META-INF/spring.factories`
- `starters/observability-spring-boot-starter/README.md` (secciones "Logs JSON" y "Migración")
- Verificación por bytecode real: `spring-boot-4.1.1.jar` →
  `org.springframework.boot.logging.structured.StructuredLoggingJsonProperties` (campo `add` como
  `Map<String, String>`, bindeable como `logging.structured.json.add.<key>`),
  `spring-configuration-metadata.json` embebido (properties `logging.structured.format.console`,
  `.file`, `logging.structured.json.context.prefix`).
