# SDD-001 — Capa devex + manifiesto + properties base en el archetype

Estado: IMPLEMENTADO Y VERIFICADO (2026-10-12). Stack fijo: Java 25 / Spring Boot 4.1.x / Maven.
Origen: análisis de `progen` (sivaprasadreddy/progen, Apache 2.0). Se toman ideas, no código Go.

## 1. Objetivo
Que `platform-architect` + `/new-service` generen un servicio con entorno de desarrollo
completo y properties de buenas prácticas, seleccionable por capacidades, sin copiar
lógica de negocio a cada proyecto (esa sigue viviendo en los starters).

## 2. Alcance

### 2.1 Manifiesto `.platform.json` (equivalente a `.progen.json`)
- Se escribe en la raíz del servicio generado: `groupId`, `artifactId`, `basePackage`,
  `bomVersion`, lista de `capabilities` (ids de `catalog.json`) y `devex` (flags de 2.2).
- Comandos nuevos del agente: `init` (genera manifiesto desde la entrevista) y
  `generate -c .platform.json` (regenera sin preguntar; también sirve para auditar drift).
- Validación contra `catalog.json` (`requires`, `conflictsWith`) antes de generar.

### 2.2 Capa devex (activable por flag)
| Ítem | Detalle |
|---|---|
| Taskfile | `Taskfile.yml`: format, test, verify, build_image, start/stop/restart, local-up/down. Compatible Windows (mvnw.cmd). |
| Spotless | plugin Maven + palantir-java-format, `spotless:apply` en `task test`. |
| ArchUnit/Taikai | test que impone la hexagonal (domain sin deps externas, sin `infrastructure` desde `domain`, sin Lombok en domain). |
| SDKMAN / mise | `.sdkmanrc` con `java=25-tem` y maven (Linux/Mac); `.mise.toml` con las mismas versiones (Windows, mise no lee maven desde `.sdkmanrc`). |
| Compose local | `compose.yml` armado según `testcontainer` de cada capacidad del catálogo + `spring-boot-docker-compose`. |
| Testcontainers dev | `TestApplication` con `@ServiceConnection` por capacidad (`SpringApplication.from(...).with(...)`). |
| GitHub Actions | build/verify en push y PR (Java 25, caché Maven). |
| Renovate | `renovate.json` con grupos Boot/Testcontainers. |
| K8s | manifests kustomize según capacidades (Deployment, Service, ConfigMap, Ingress opcional, deps locales). Respeta ADR-010 (no-preemptible). |
| Opcionales | MailPit, Swagger UI (solo local), BootUI. |

### 2.3 Properties base (reemplaza el `application.yml` mínimo del archetype)
Siempre (YAML, con `${VAR:default}` para lo que cambia por ambiente):
- `spring.threads.virtual.enabled=true`, `server.compression.enabled=true`, `server.http2.enabled=true`.
- `spring.config.import=optional:file:.env.properties` (secretos locales fuera del repo).
- `management`: exposure `health,info,prometheus`, `health.show-details=when_authorized`, probes on.
- `logging.pattern.correlation` con `traceId/spanId`; `logging.include-application-name=false`.
- Perfil `local`: `lazy-initialization=true`, `exposure=*`, `show-details=always`.
- Perfil `production`: sin stack trace, swagger off, `show-details` restringido.

Si la capacidad `persistence` está activa:
- Hikari: `auto-commit=false`.
- JPA: `open-in-view=false`, `ddl-auto=validate`, `show-sql` solo en local.
- Hibernate: `jdbc.batch_size=25`, `order_inserts/updates=true`,
  `query.fail_on_pagination_over_collection_fetch=true`, `query.in_clause_parameter_padding=true`,
  `connection.provider_disables_autocommit=true`, `jdbc.time_zone=UTC`;
  local: `generate_statistics=true`, `log_slow_query=1000`.

Si `observability`: OTLP via `${METRICS_EXPORT_URL}`, `${TRACES_EXPORT_URL}`, `${LOGS_EXPORT_URL}`,
`management.tracing.export.enabled=${TRACING_ENABLED:false}`.

Si `openapi`/REST: API versioning (`spring.mvc.apiversion.*`), CORS configurable.

Regla del repo: configuración propia por `@ConfigurationProperties` con Record, nunca `@Value`.
Se descarta de progen: `app.jwt.secret` con valor por defecto (anti-patrón; va a Secret Manager).

### 2.4 Dónde vive cada cosa
- Archetype: estructura, Taskfile, Spotless, SDKMAN, CI, Renovate, test ArchUnit, properties base.
- Starters: siguen siendo la fuente de la lógica y de sus propias properties por defecto
  (auto-config); el archetype solo sobreescribe lo que un servicio necesita decidir.
- `catalog.json`: se amplía con `compose` (imagen/puertos/env) y `k8s` (snippet) por capacidad.

## 3. Fuera de alcance
CLI en Go, Angular/Thymeleaf/HTMX, RabbitMQ, AWS/Floci, MySQL/MariaDB, Gradle, jOOQ.

## 4. Criterios de aceptación
1. `generate` con 3 capacidades distintas produce proyectos que compilan y pasan `task test` bajo JDK 25.
2. `task local-up` levanta solo las dependencias de las capacidades elegidas.
3. El test ArchUnit falla si se importa `infrastructure.*` desde `domain`.
4. Regenerar desde `.platform.json` sobre un servicio existente reporta el drift sin pisar código.
5. Ninguna property trae credencial por defecto utilizable en producción.

## 5. Plan por fases (TDD donde aplique)
1. Properties base + perfiles (menor riesgo, mayor valor inmediato).
2. Taskfile + Spotless + SDKMAN + ArchUnit.
3. Compose + Testcontainers dev (requiere ampliar `catalog.json`).
4. CI + Renovate + K8s.
5. `.platform.json` + comandos `init`/`generate` en `platform-architect` y `/new-service`.

## 6. Decisiones (respondidas 2026-10-12)
1. Task: se genera `Taskfile.yml` y se conserva el `Makefile` (Task es opcional).
2. Imagen: `IMAGE_NAME`/`imageName` con default `gallardofabian/<artifactId>`, configurable
   (`-DimageName` al generar, `IMAGE_NAME` en Task, `vars.IMAGE_NAME` en CI). Pruebas en Render
   (`render.yaml`; la app toma `PORT`).
3. K8s: kustomize (`deployment/base`) por defecto; Cloud Run fuera de alcance.

## 7. Resultado de la implementación
- Archetype: propiedades `capabilities` e `imageName`; pom/application.yml/compose/TestcontainersConfig/
  configmap condicionados por capacidad (Velocity). Manifiesto `.platform.json`. `.gitignore` vía script
  post-generación (el empaquetado de archetypes lo descarta).
- Verificado: reactor completo (20 starters + archetype) en verde; servicio por defecto y servicio con
  14 capacidades (Postgres, Redis, Mongo, Kafka, RabbitMQ reales por Testcontainers) con 13/13 tests;
  imagen Jib con nombre configurable arrancando con `PORT` distinto (readiness 200).
- Hallazgos corregidos: `protobuf-java` 4.33.2 (libraries-bom) rompía OTLP -> fijado en `platform-bom`;
  `spring-boot-docker-compose` viajaba en la imagen y abortaba en producción -> habilitado solo en `local`;
  beans de test chocaban con beans de Boot (`mongo`) -> sufijo `Container`.
- No verificado: `task` (go-task no está instalado; solo se validó la sintaxis YAML), `kubectl apply`,
  despliegue real en Render. CI de GitHub no se ejecutó.
- Pendiente conocido (previo a este trabajo): el demo `SampleItemNotFoundException` no hereda de
  `BaseDomainException`, por eso `GET` de un id inexistente devuelve 500 en vez de 404.
