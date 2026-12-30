# Changelog

Todos los cambios relevantes del ecosistema. Se genera con `python tools/release.py X.Y.Z` a partir de los mensajes de commit (`tipo(scope): descripcion`); no se edita a mano.

## [2.29.0] - 2026-12-30

### Novedades
- archetype: opcion db-neon para usar Neon como base desplegada

### Correcciones
- jobs,saga: renovar el lease mientras el trabajo corre
- deps: update dependency org.springdoc:springdoc-openapi-starter-webmvc-ui to v3.3.0 (#114)

## [2.28.1] - 2026-12-23

### Correcciones
- deps: update dependency io.github.wimdeblauwe:htmx-spring-boot-thymeleaf to v6.1.1
- deps: update spring-boot-y-cloud
- deps: update dependency org.springframework.ai:spring-ai-bom to v2.1.1
- deps: update dependency com.google.protobuf:protobuf-bom to v4.37.1

### Otros cambios
- chore(deps): update template-npm
- test(archetype): esperar la saga del test de idempotencia para que no ensucie los siguientes
- chore(deps): update node.js to v26.15.1
- chore(deps): update maven docker tag to v3.10.3

## [2.28.0] - 2026-12-22

### Correcciones
- kafka,pubsub,jobs,saga: sin perdida ni doble ejecucion; PollingLifecycle y outbox con despertar tras commit

## [2.27.0] - 2026-12-21

### Novedades
- eventsourcing: starter de event sourcing, capacidad del archetype y receta CQRS (#103)

### Correcciones
- saga: compensar el paso con resultado incierto y agregar onCommit para el outbox
- deps: update dependency com.google.cloud:spring-cloud-gcp-dependencies to v8.4.1
- deps: update dependency com.google.cloud:libraries-bom to v26.97.0
- deps: update dependency com.google.protobuf:protobuf-bom to v4.37.0

### Otros cambios
- refactor(core,saga,outbox,jobs): Backoff compartido para los reintentos persistidos y condicionales simplificados
- chore(deps): update dependency io.github.git-commit-id:git-commit-id-maven-plugin to v10.1.1
- chore(deps): update template-npm to v22.3.2
- docs(agents): preguntas de decision de datos en platform-architect
- chore(deps): update template-npm (#95)
- chore(deps): update dependency com.google.errorprone:error_prone_core to v2.54.0
- chore(deps): update dependency com.google.cloud.tools:jib-maven-plugin to v3.5.4 (#94)
- docs(saga): el CHANGELOG del starter pasa a la seccion 2.26.0 (#93)

## [2.26.0] - 2026-12-18

### Novedades
- saga: metricas, health de sagas atascadas, cancelar y limpieza de sagas terminadas (#92)
- saga: senal temprana, un signal antes de llegar al paso awaits ya no se pierde (#91)

### Otros cambios
- docs: CHANGELOG de cada starter al dia con los releases 2.17.0 a 2.25.0 (#90)

## [2.25.0] - 2026-12-18

### Novedades
- redis: cache hibrida opt-in con L1 Caffeine e invalidacion por pub/sub (#87)

### Correcciones
- redis,errors: escrituras de cache inmediatas y 403/401 de seguridad (#89)
- archetype: quitar CacheIsolationIntegrationTest, flaky y sin valor propio (#88)

## [2.24.0] - 2026-12-18

### Novedades
- recetas, regla de key explicita en @Cacheable y test de aislamiento de cache (#86)
- archetype: Idempotency-Key opcional en el alta del CRUD de ejemplo (#60)

### Correcciones
- deps: update dependency com.google.cloud:spring-cloud-gcp-dependencies to v8.3.2 (#61)

### Otros cambios
- chore(deps): update github/codeql-action digest to 536ab0c (#66)
- chore(deps): update nginx docker tag to v1.31 (#67)

## [2.23.0] - 2026-12-17

### Novedades
- archetype: capacidades jobs y webhook (#85)

## [2.22.1] - 2026-12-17

### Correcciones
- jms: el sink Rabbit del outbox no se registraba con el RabbitTemplate de Spring Boot (#84)

## [2.22.0] - 2026-12-17

### Novedades
- jobs,webhook: cola de trabajos con lease y recepcion de webhooks firmados (#83)

## [2.21.0] - 2026-12-17

### Novedades
- core,mongo: puerto ReadModelRepository y adaptador Mongo con proyeccion versionada (#82)

## [2.20.0] - 2026-12-17

### Novedades
- 2.20.0 saga, outbox y redis (KeyValueStore, cache segura) (#81)

## [2.19.0] - 2026-12-16

### Novedades
- jms,persistence: sink Rabbit verificable e Inbox transaccional (#80)

## [2.18.0] - 2026-12-14

### Novedades
- core,errors: @Idempotent para controladores MVC con header Idempotency-Key (#79)
- api: capacidad saga en el archetype y pendientes menores de los starters (#78)

## [2.17.0] - 2026-12-13

### Novedades
- api: graphql y grpc como opciones del servicio (starters y archetype) (#77)

## [2.16.0] - 2026-12-13

### Novedades
- saga: starter de saga orquestada y embebida (#76)
- core,persistence: idempotencia por request con resultado guardado (#75)

## [2.15.1] - 2026-12-13

### Correcciones
- outbox: OutboxEvents se crea despues de la autoconfiguracion de Jackson (#74)

## [2.15.0] - 2026-12-13

### Novedades
- outbox,archetype: sinks Rabbit y Pub/Sub, capacidad outbox del archetype (#73)

## [2.14.0] - 2026-12-13

### Novedades
- outbox,kafka: starter outbox transaccional con relay SKIP LOCKED y KafkaOutboxSink (CloudEvents binario) (#72)

### Otros cambios
- docs(adr): ADR-017 aceptada, outbox propio tras el spike con Modulith (#71)

## [2.13.0] - 2026-12-13

### Novedades
- errors,testing,archetype: DependencyUnavailableException y archetype sobre el starter de testing (#70)

## [2.12.0] - 2026-12-13

### Novedades
- testing: reglas hexagonales, Taikai, contrato OpenAPI y JWKS de prueba (#69)

## [2.11.0] - 2026-12-12

### Novedades
- security: modo resource, archetype jwt-resource sin codigo propio, dedupe kafka por ce_id (#68)

## [2.10.0] - 2026-12-12

### Novedades
- errors: ProblemFactory, ApiV1 y ApiV1ExceptionHandler en el starter de errores (#65)

## [2.9.0] - 2026-12-12

### Novedades
- archetype: opcion jwt-resource (#64)

### Correcciones
- archetype: la capacidad httpclient incluye spring-boot-starter-restclient (#63)

## [2.8.0] - 2026-12-11

### Novedades
- httpclient: timeouts, builder de Boot y reenvio opcional del Authorization

### Correcciones
- resilience: el starter trae AspectJ y prueba la receta con @Retry y @CircuitBreaker

## [2.7.2] - 2026-12-10

### Correcciones
- archetype: scale-local quedaba en servicios sin modules y sin validar

### Otros cambios
- ci(archetype): matriz de combinaciones en GitHub, con la del lab

## [2.7.1] - 2026-12-10

### Otros cambios
- test(archetype): el smoke valida las imagenes de nginx y k6 que entrega el compose
- chore(deps): update nginx docker tag to v1.29
- chore(deps): update grafana/k6 docker tag to v1.8.3

## [2.7.0] - 2026-12-10

### Novedades
- archetype: opcion scale-local con nginx, dos instancias y carga k6 (SDD-014)

### Otros cambios
- ci(archetype): probar scale-local con la variante web, mongo y rabbitmq

## [2.6.0] - 2026-12-10

### Novedades
- starters: ETags e If-Match en errores y cookie de refresh en jwt
- archetype: opcion module-schemas y cache que no tumba la API
- modules: ModuleBoundariesTest, regla de dominio con Modulith y tabla configurable del IdempotencyStore JDBC; SDD-013
- persistence: el IdempotencyStore JDBC gana al del core; SDD-011/012 y ADR-008..012
- archetype: pantallas desde maquetas con new_entity --ui=thymeleaf y e2e para web-ui (SDD-010 fase 1, 2.7.0)
- archetype: flag includeSample para generar sin el CRUD de ejemplo (SDD-009, 2.6.0)

### Correcciones
- deps: update dependency com.google.cloud:libraries-bom to v26.95.0

### Otros cambios
- docs(labs): module-schemas y diagramas por cambio de arquitectura
- chore(deps): update node.js to v26.15.0
- chore(deps): update template-npm to v5.3.1
- chore(deps): update dependency io.github.git-commit-id:git-commit-id-maven-plugin to v10.0.2
- docs(specs): SDD-009 y SDD-010 aprobados (flag includeSample y carpeta maquetas)
- docs(specs): SDD-010 rev. 2, maquetas por front validadas por new_entity
- docs(specs): SDD-009 archetype sin ejemplo y SDD-010 maquetas a pantallas (borradores)
- chore(deps): update dependency prettier to v3.10.2

## [2.5.1] - 2026-12-05

### Otros cambios
- chore(deps): task 3.55.0 y Jib 3.5.3
- chore(deps): Taikai 3.1.0 y actualizaciones de Renovate

## [2.5.0] - 2026-12-05

### Novedades
- archetype: opcion modules con Spring Modulith, jMolecules y generadores DDD

### Otros cambios
- chore(deps): update template-npm
- ci(publish): inputs de credenciales de setup-java sin alias deprecados

## [2.4.0] - 2026-11-29

### Otros cambios
- chore(deps): ShedLock 7 en el BOM, Node 26 LTS y dependencias al dia
- chore(deps): update template-npm
- chore(deps): update dependency @axe-core/playwright to v4.14.1

## [2.3.0] - 2026-11-25

### Novedades
- archetype: prohibir RestTemplate y exigir @HttpExchange sobre RestClient

## [2.2.0] - 2026-11-24

### Novedades
- testing: Testcontainers 2 y Taikai 3

### Correcciones
- deps: update shedlock monorepo

### Otros cambios
- chore(deps): automerge de Renovate para minor y parche cuando el CI esta en verde

## [2.1.2] - 2026-11-24

### Correcciones
- deps: update dependency com.google.protobuf:protobuf-bom to v4.36.2
- deps: update dependency org.webjars.npm:htmx.org to v4.0.2
- deps: update dependency net.ttddyy.observation:datasource-micrometer-spring-boot to v2.3.1

### Otros cambios
- chore(deps): update github/codeql-action action to v4
- chore(deps): update actions/upload-artifact action to v7
- chore(deps): update actions/setup-node action to v7
- chore(deps): update actions/setup-java action to v6
- chore(deps): update actions/checkout action to v7
- chore(deps): update template-npm
- chore(deps): update node.js to v24.22.3
- chore(deps): update maven docker tag to v3.10.0
- chore(deps): update dependency org.sonarsource.scanner.maven:sonar-maven-plugin to v3.11.0.3922
- chore(deps): update apache/kafka-native docker tag to v3.9.2
- chore(deps): Renovate no toca las imagenes de compose con tag de version mayor flotante
- chore(deps): Renovate no toca las imagenes de Postgres
- chore(deps): update maven docker tag to v3.9.16
- chore(deps): pin dependencies
- chore(deps): configuracion de Renovate para el ecosistema

## [2.1.1] - 2026-11-23

### Novedades
- archetype: los servicios nuevos nacen con infrastructure y api @NullMarked

### Otros cambios
- docs(samples): ai-rag-sample en Spring Boot 4.2

## [2.1.0] - 2026-11-22

### Otros cambios
- chore(deps): Spring Cloud 2026.0.0 y demas dependencias estables; corrige opentelemetry-api desfasado; smoke del archetype
- chore(deps): Spring Boot 4.1.2 -> 4.2.0 (GA 2026-11-19)
- ci: agrega verificacion del reactor en cada cambio y fija las actions por SHA

## [2.0.21] - 2026-11-22

### Novedades
- observability: el starter instala el appender de logs de OpenTelemetry (tambien con inicializacion perezosa)
- archetype: opcion obs-default-on para elegir si la telemetria nace encendida o apagada

### Otros cambios
- test(archetype): SampleItemControllerTest con MockMvcTester

## [2.0.20] - 2026-11-21

### Novedades
- archetype: tareas por fase (dev, post_deploy, mantenimiento, fin) adaptadas a las capacidades
- selector: obs-cloud junto a observability y descripcion de cada opcion al pasar el mouse
- archetype: guia de tareas y tareas padre (setup, up, down, ship, e2e_render, obs_check)

## [2.0.19] - 2026-11-21

### Correcciones
- archetype: render.yaml sin el apagado de metricas y con las variables de Grafana Cloud cuando hay obs-cloud

## [2.0.18] - 2026-11-21

### Novedades
- selector: opcion obs-cloud en el catalogo con pruebas de dependencia y orden
- archetype: logs por OTLP, observabilidad opcional y opcion obs-cloud para Grafana Cloud

## [2.0.17] - 2026-11-20

### Novedades
- archetype: tests de ejemplo con slice DataJpaTest y e2e con RestTestClient

### Correcciones
- gcp-bigquery: AbstractGcsJsonLoader pasa a Jackson 3 y acepta Storage inyectable

## [2.0.16] - 2026-11-20

### Novedades
- archetype: NullAway con JSpecify en modo onlyNullMarked para domain y application
- archetype: customManagers de Renovate, skill apply-renovate-prs y target sbom
- archetype: skill spring-boot-hexagonal, reglas Taikai y JaCoCo estricto

### Correcciones
- persistence: reclamo condicional de claves vencidas en JdbcIdempotencyStore

### Otros cambios
- docs(batch): como reanudar un job tras un reinicio

## [2.0.15] - 2026-11-20

### Novedades
- k8s: overlay de minikube con Skaffold parametrizado

### Correcciones
- ci: CodeQL tambien escucha la rama master

## [2.0.14] - 2026-11-19

### Novedades
- e2e: accesibilidad con axe, diseno en celular y login incorrecto
- spa: rediseno verde y turquesa con tema claro y oscuro, y paginas 403, 404 y 500

### Correcciones
- spa: el backend entrega /forbidden y /server-error al SPA

## [2.0.13] - 2026-11-19

### Novedades
- e2e: task e2e_report abre el reporte HTML desde la raiz del servicio
- release: script de publicacion con CHANGELOG automatico, fechas y notas de la Release en GitHub
- e2e: ambientes con nombre en environments.json y E2E_ENV (SDD-008)

### Correcciones
- ci: el ci.yml generado usa java-version 25 explicito (setup-java no lee .sdkmanrc)

## [2.0.12] - 2026-11-19

### Novedades
- spa: pruebas e2e con Playwright, ruta /items en AngularForwardController y e2e.yml manual (SDD-008)
- spa: acceso desde el dashboard a Items en las dos variantes del front

## [2.0.11] - 2026-11-19

### Novedades
- archetype: pantalla de Items en el front Angular, render.yaml free, package antes de jib, task en mise (SDD-007)
- archetype: render.yaml en plan free con JVM para 512 MB y registro de prueba; guia de despliegue en Render

### Correcciones
- archetype: la imagen incluye el front (package antes de jib) y Config Server apagado en Render

## [2.0.10] - 2026-11-18

### Novedades
- archetype: web-ui con tres modos de autenticacion (usuario fijo, usuarios en base, pantallas + API JWT) y selector explicativo (SDD-006)
- tools: selector explica los modos de autenticacion de web-ui (SDD-006 etapa 1)

### Otros cambios
- docs: SDD-006 modos de autenticacion de web-ui (borrador)

## [2.0.9] - 2026-11-18

### Novedades
- tools: selector reutiliza el servicio ya generado y abre Docker si esta apagado
- tools: package de solo lectura, derivado de groupId y artifactId

### Correcciones
- archetype: puerto OTLP 4317 en lgtm y api.http con registro y login para jwt-auth

### Otros cambios
- chore(tools): version por defecto del selector a 2.0.8

## [2.0.8] - 2026-11-17

### Novedades
- archetype: pool Hikari y compresion configurables por entorno
- tools: selector encadena generar, mvn verify y abrir IntelliJ, con mensajes de error

### Otros cambios
- docs: lanzador Nuevo-Servicio.bat, guia para otra maquina y PDF de la guia

## [2.0.7] - 2026-11-15

### Correcciones
- archetype: spring.config.import con capacidad config; feat: pedidos .http (http/)
- tools: selector en 5 columnas para dar mas alto a la salida
- tools: area de salida del selector mas grande, con scroll y fuente monoespaciada

## [2.0.6] - 2026-11-15

### Novedades
- tools: selector de capacidades con ventana tkinter (fase 6 SDD-004)

### Otros cambios
- docs: version vigente 2.0.6

## [2.0.5] - 2026-11-15

### Novedades
- archetype: Flyway por perfil (seed local) e interruptor del login app.auth.enabled con guarda para production

### Otros cambios
- docs: version vigente 2.0.5
- docs: version vigente 2.0.4

## [2.0.4] - 2026-11-13

### Correcciones
- archetype: una sola declaracion de spring-boot-starter-security en el pom generado

## [2.0.3] - 2026-11-13

### Novedades
- archetype: generador de entidades tools/NewEntity.java (task new_entity) y SDD-005
- archetype: CRUD completo de ejemplo (SampleItem) con JPA, paginacion y pruebas

## [2.0.2] - 2026-11-13

### Novedades
- PageResponse, 400 y pasaje de status de Spring MVC, paginas de error web, auditoria en usuarios, bootui, comandos Task y CodeQL
- archetype: cache con Redis (spring-boot-starter-cache, @EnableCaching, spring.cache.type=redis)
- archetype: capacidad rabbitmq como alias de jms y rabbit habilitado por defecto

### Otros cambios
- docs: plan de fase 6 (selector de capacidades con ventana), pendiente
- docs: version publicada 2.0.1

## [2.0.1] - 2026-11-12

### Correcciones
- publish: distributionManagement en el archetype para publicar en GitHub Packages

## [2.0.0] - 2026-11-12

### Novedades
- oidc: modo oidc estÃ¡ndar con Keycloak local (fase 5 SDD-004)
- archetype: credenciales de base de datos desde Secret en Kubernetes y pruebas de componentes del front
- publish: publicacion en GitHub Packages y consumo desde servicios generados (SDD-004)
- archetype: integracion de jwt-auth/spa en Render, Kubernetes y Taskfile (SDD-004 fase 4)
- archetype: capacidad spa, front Angular 22 + Tailwind 4 con login propio JWT (SDD-004 fase 3)
- archetype: capacidad jwt-auth, usuarios JPA, registro, login y refresh por cookie (SDD-004 fase 2)
- jwt: jwt-spring-boot-starter y switch app.infra.security.mode (SDD-004 fase 1)
- docker-local: Keycloak 26.8.2 con realm ecosystem importable para pruebas locales
- ai: capacidades ai, vectorstore, rag y decision (SDD-003, ADR-004/005) y sample ai-rag
- archetype: .mise.toml para gestionar JDK y Maven en Windows sin WSL
- archetype: capacidades web-ui y mail, soporte Render con Postgres/Redis
- archetype: capa devex por capacidades, manifiesto .platform.json y properties base
- starters: mejoras en core, grpc, kafka, observability y pubsub + ADRs
- monorepo inicial spring-boot-ecosystem-4x (Boot 4.1.1 / Java 25)

### Correcciones
- security: excluded-paths del filtro api-key no excluian ninguna ruta
- docker-local: firstName/lastName en usuarios del realm y start_period de 120s, verificado contra Keycloak real

### Otros cambios
- docs: settings-ecosistema.xml listo para generar el primer servicio desde GitHub Packages
- test(decision): timeout de 5s en tests normales, el test de timeout conserva uno corto
- chore(deps): Spring Boot 4.1.1 -> 4.1.2 en platform-parent
- docs(sdd): SDD-004 aprobado, un solo mecanismo de auth por vez via app.infra.security.mode
- docs(sdd): SDD-004 borrador capacidades spa (Angular + Tailwind) y jwt-auth
- docs(diagrams): jerarquia, combinaciones y formas de uso del ecosistema (Archify)
- docs: README raiz con instalacion en otra maquina
- chore: forzar LF en scripts .sh
- docs(claude): versionar agente platform-architect y comando /new-service
