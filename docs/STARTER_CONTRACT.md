# Contrato de starter + gotchas verificados de Boot 4.1.1 / Java 25

> Nota 2026-11-22: los gotchas de abajo se verificaron contra Boot 4.1.1. El reactor completo (parent, BOM, 20 starters y archetype) compila y pasa sus tests tambien con Boot 4.2.0 y Spring Cloud 2026.0.0; la unica ruptura fue `spring-boot-starter-amqp` -> `spring-boot-starter-rabbitmq` en el starter JMS.

Referencia única para construir cualquier starter de este ecosistema — evita
repetir este texto en cada prompt de delegación. Los dos starters ya
construidos y validados (`core-spring-boot-starter`,
`error-handling-spring-boot-starter`) son la plantilla viva: leerlos antes de
escribir código nuevo.

## Los 11 puntos del contrato (+ el punto 12, solo para mensajería)

1. Módulo único `jar`, paquete `com.nacionservicios.emv.<dominio>.autoconfigure` (subpaquetes si aplica).
2. Registro en `src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` (nunca `spring.factories` para clases `@AutoConfiguration`). Excepción: SPIs que Boot solo carga vía `spring.factories` porque corren antes de que exista `ApplicationContext` (hoy, `EnvironmentPostProcessor` — ver `StructuredLoggingEnvironmentPostProcessor` de `observability-spring-boot-starter` y `docs/adr/ADR-003-native-structured-logging.md`). No aplica a `@AutoConfiguration`, que siempre va por `.imports`.
3. `@AutoConfiguration(after = {...})` cuando el orden importa.
4. `@ConditionalOnClass` sobre la librería subyacente — el starter debe ser inerte sin la dependencia real.
5. `@ConditionalOnProperty(prefix = "app.infra.<dominio>", name = "enabled", matchIfMissing = true)`.
6. `@ConditionalOnMissingBean` en TODOS los `@Bean`.
7. Properties como record con `@DefaultValue` de `org.springframework.boot.context.properties.bind.DefaultValue`. `spring-boot-configuration-processor` `optional=true`.
8. `additional-spring-configuration-metadata.json`.
9. Test `ApplicationContextRunner`/`WebApplicationContextRunner`: bean presente, bean ausente con `enabled=false`, `@ConditionalOnMissingBean` respeta bean custom (patrón "Marker subclass", ver `ErrorHandlingAutoConfigurationTest`).
10. `README.md` (tabla de properties) + `CHANGELOG.md` (Keep a Changelog, `[2.0.0] - 2026-09-06`).
11. Entrada en `catalog.json` (la actualiza el orquestador central, no el agente que construye el starter).

## Punto 12 — Starters de mensajería: clase base con template method

Aplica solo a `category: mensajeria` (kafka, pubsub, jms y los que vengan). Un starter de
mensajería no cumple el contrato si expone solo helpers de idempotencia: el consumidor
termina copiando el mismo flujo en cada listener de cada microservicio. Además del helper,
el starter **debe** exponer una clase base `Abstract<Broker>Listener<T>` con esta forma —
idéntica entre brokers, para que migrar de uno a otro sea cambiar el `extends`:

| Miembro | Rol |
|---|---|
| `protected abstract void handle(T payload, <MensajeNativo> message)` | único método obligatorio de negocio |
| `protected abstract Class<T> payloadType()` | tipo esperado del payload |
| `protected Optional<String> businessKey(<MensajeNativo>)` | clave de dominio; vacío = coordenada del broker |
| `protected Duration idempotencyTtl()` | default 10m, el mismo del core-starter |
| `protected T deserialize(<MensajeNativo>)` | conversión, con el mecanismo idiomático del broker |
| `protected void onDuplicate(<MensajeNativo>)` | gancho, no decide el ack |
| `protected void onFailure(<MensajeNativo>, RuntimeException)` | gancho previo al rethrow (dead-letter por regla de negocio) |
| `public final void onMessage(...)` | el template, `final` — el orden de los pasos no se sobreescribe |

Reglas del template, iguales en todos los brokers:

1. Compone sobre el helper de idempotencia existente y sobre `IdempotencyStore` del
   core-starter. **Nunca** reimplementa `tryAcquire` / `markCompleted` / `release`.
2. Clave determinística siempre (`IdempotencyKeyGenerator`), nunca UUID random.
3. Duplicado → no invoca `handle`, no toca el store, **acka igual** (si no, el mensaje se
   reentrega para siempre).
4. Éxito → `markCompleted` y después ack. Nunca al revés.
5. Fallo → `release(key)`, nunca `markCompleted`, nunca ack, `nack` si el broker lo tiene, y
   **re-lanza** la excepción para que el reintento lo decida la infraestructura del broker.
6. MDC con las constantes de `AppConstants.Mdc` del core-starter (`MESSAGING_SOURCE`,
   `MESSAGE_ID`, `IDEMPOTENCY_KEY`, `CORRELATION_ID`) y restauración del contexto previo en
   el `finally` — nunca `MDC.clear()` a ciegas, nunca claves inventadas por el starter.
7. `correlationId` del header/atributo `AppConstants.CORRELATION_ID_HEADER` si viene,
   sanitizado con `CORRELATION_ID_SANITIZE_REGEX`; si no viene, la identidad determinística
   del mensaje (nunca un UUID nuevo, o se pierde la correlación entre reentregas).
8. La clase base **no es un bean**: la extiende el listener del servicio. La anotación de
   suscripción (`@KafkaListener`, `subscribe(...)`) queda en la subclase — topic, grupo y
   factory son decisión del servicio.
9. Tests obligatorios de la clase base: caso feliz, duplicado (no reprocesa), excepción en
   `handle` (no marca completado, no acka, propaga), y MDC poblado + restaurado.
10. El patrón manual anterior no se borra del README: se documenta como "también soportado"
    para ack fuera de orden, lote y control fino.

Referencia viva: `AbstractIdempotentKafkaListener` y `AbstractIdempotentPubsubListener`.

## Gotchas de Boot 4.1.1 / Spring Framework 7 verificados por compilación real

Package renames confirmados abriendo los jars reales de Maven Central — no adivinar, usar estos:

| Clase | Paquete en Boot 4.1.1 / Spring 7 | Nota |
|---|---|---|
| `ObjectProvider` | `org.springframework.beans.factory.ObjectProvider` | NO `org.springframework.util` |
| `@Order` (de método) | `org.springframework.core.annotation.Order` | NO `org.springframework.web.bind.annotation` (no existe ahí) |
| `FilterRegistrationBean` | `org.springframework.boot.web.servlet.FilterRegistrationBean` | sin cambios respecto a 3.x |
| `@WebMvcTest` | `org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest` | movido por la modularización (antes `org.springframework.boot.test.autoconfigure.web.servlet`) |
| `@MockBean` | **eliminado** | usar `@org.springframework.test.context.bean.override.mockito.MockitoBean` (de `spring-test`, no de Boot) |
| `MockMvc`, `MockMvcRequestBuilders`, `MockMvcResultMatchers` | sin cambios (`org.springframework.test.web.servlet.*`) | verificado en `spring-test:7.0.9` |

Starters modularizados confirmados existentes en Maven Central para 4.1.1 (no inventar nombres, verificar contra `https://repo1.maven.org/maven2/org/springframework/boot/<artifact>/maven-metadata.xml` si hay dudas):
`spring-boot-starter-webmvc`, `spring-boot-starter-webmvc-test`, `spring-boot-starter-kafka`, `spring-boot-starter-data-mongodb`, `spring-boot-starter-data-redis`, `spring-boot-starter-oauth2-resource-server`, `spring-boot-starter-batch`, `spring-boot-starter-amqp`, `spring-boot-starter-artemis`, `spring-boot-starter-data-jpa`, `spring-boot-starter-opentelemetry`, `spring-boot-starter-security`, `spring-boot-starter-oauth2-client`.

Otras coordenadas verificadas: `springdoc-openapi-starter-webmvc-ui:3.1.0`, `resilience4j-spring-boot4:2.4.0`, `org.springframework.grpc:spring-grpc-{server,client}-spring-boot-starter:1.1.1`, `net.javacrumbs.shedlock:shedlock-spring:7.10.0`, `com.ibm.mq:com.ibm.mq.jakarta.client:9.4.5.1`, `org.testcontainers:testcontainers-bom:2.0.5` (gestionado por Spring Boot), `flyway-core:13.5.0`.

## Errores de proceso a evitar (ya nos pasaron)

- **Un `--` dentro del texto de un comentario XML rompe el parseo del pom** (regla real de XML, no capricho). Nunca usar guion doble en comentarios de `pom.xml` ni de `archetype-resources/pom.xml`.
- `platform-parent`, `platform-bom` y `core-spring-boot-starter` ya están instalados en `.m2` — construir y validar cada starter de forma standalone (`mvn -f starters/<x>/pom.xml install`), sin tocar el pom raíz del monorepo ni pisar el trabajo de otros starters en paralelo.
- Maven debe correr bajo JDK 25 (`JAVA_HOME="C:/Program Files/Eclipse Adoptium/jdk-25.0.4.101-hotspot"`) — JDK 21 es el default de la máquina y no compila `--release 25`.
