# Contrato de starter + gotchas verificados de Boot 4.1.1 / Java 25

Referencia única para construir cualquier starter de este ecosistema — evita
repetir este texto en cada prompt de delegación. Los dos starters ya
construidos y validados (`core-spring-boot-starter`,
`error-handling-spring-boot-starter`) son la plantilla viva: leerlos antes de
escribir código nuevo.

## Los 11 puntos del contrato

1. Módulo único `jar`, paquete `com.nacionservicios.emv.<dominio>.autoconfigure` (subpaquetes si aplica).
2. Registro en `src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` (nunca `spring.factories`).
3. `@AutoConfiguration(after = {...})` cuando el orden importa.
4. `@ConditionalOnClass` sobre la librería subyacente — el starter debe ser inerte sin la dependencia real.
5. `@ConditionalOnProperty(prefix = "app.infra.<dominio>", name = "enabled", matchIfMissing = true)`.
6. `@ConditionalOnMissingBean` en TODOS los `@Bean`.
7. Properties como record con `@DefaultValue` de `org.springframework.boot.context.properties.bind.DefaultValue`. `spring-boot-configuration-processor` `optional=true`.
8. `additional-spring-configuration-metadata.json`.
9. Test `ApplicationContextRunner`/`WebApplicationContextRunner`: bean presente, bean ausente con `enabled=false`, `@ConditionalOnMissingBean` respeta bean custom (patrón "Marker subclass", ver `ErrorHandlingAutoConfigurationTest`).
10. `README.md` (tabla de properties) + `CHANGELOG.md` (Keep a Changelog, `[2.0.0] - 2026-09-06`).
11. Entrada en `catalog.json` (la actualiza el orquestador central, no el agente que construye el starter).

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

Otras coordenadas verificadas: `springdoc-openapi-starter-webmvc-ui:3.1.0`, `resilience4j-spring-boot4:2.4.0`, `org.springframework.grpc:spring-grpc-{server,client}-spring-boot-starter:1.1.1`, `net.javacrumbs.shedlock:shedlock-spring:7.10.0`, `com.ibm.mq:com.ibm.mq.jakarta.client:9.4.5.1`, `org.testcontainers:testcontainers-bom:1.21.4`, `flyway-core:13.5.0`.

## Errores de proceso a evitar (ya nos pasaron)

- **Un `--` dentro del texto de un comentario XML rompe el parseo del pom** (regla real de XML, no capricho). Nunca usar guion doble en comentarios de `pom.xml` ni de `archetype-resources/pom.xml`.
- `platform-parent`, `platform-bom` y `core-spring-boot-starter` ya están instalados en `.m2` — construir y validar cada starter de forma standalone (`mvn -f starters/<x>/pom.xml install`), sin tocar el pom raíz del monorepo ni pisar el trabajo de otros starters en paralelo.
- Maven debe correr bajo JDK 25 (`JAVA_HOME="C:/Program Files/Eclipse Adoptium/jdk-25.0.4.101-hotspot"`) — JDK 21 es el default de la máquina y no compila `--release 25`.
