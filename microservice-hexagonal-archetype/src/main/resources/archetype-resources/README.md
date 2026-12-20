#set( $symbol_pound = '#' )
# ${artifactId}

Generado por `microservice-hexagonal-archetype` sobre `platform-parent` +
`platform-bom` (Spring Boot 4.2 / Java 25).

${symbol_pound}${symbol_pound} Estructura

```
src/main/java/${package}
  domain/{model,port/in,port/out,exception}   sin Lombok, sin deps externas
  application/{usecase,dto}                    records + @Service
#if( $includeSample == "true" )
  infrastructure/persistence                   adaptador de SampleItemRepository (JPA + PostgreSQL con persistence; en memoria sin ella)
#else
  infrastructure/persistence                   adaptadores de los puertos de salida (JPA + PostgreSQL con persistence)
#end
  api/{rest,request,response}                  controller + records de entrada/salida
```

#if( $includeSample == "true" )
El ejemplo `SampleItem*` es un CRUD completo (domain → application → infrastructure → api):
`POST/GET/PUT/DELETE /api/v1/sample-items` y `GET /api/v1/sample-items?page=0&size=20` (paginado, con metadatos).
Con `persistence` guarda en la tabla `sample_item` (migración `V2__create_sample_item.sql`, con auditoría); el nombre es único (409 si se repite).
Está escrito con Java 25: records con validación en el constructor, `_` en lambdas y Spring Boot 4. **Reemplazarlo por la lógica de negocio real y borrar
el ejemplo** una vez que el primer caso de uso real esté andando.
#else
Este servicio se generó sin CRUD de ejemplo (`includeSample=false`): creá la primera entidad con `task new_entity` (ver más abajo).
#end

#set( $webCaps = ",${capabilities}," )
#if( $webCaps.contains(",web-ui,") )
${symbol_pound}${symbol_pound} Pantallas y pruebas e2e

- `task new_entity -- Alumno nombre:String edad:Integer --ui=thymeleaf` genera el CRUD y sus pantallas en `/alumnos`
  (listado, formulario y detalle), con el enlace en el menu, pruebas `@WebMvcTest` y `e2e/tests/alumno.spec.ts`.
- Las pantallas salen de `maquetas/thymeleaf/`: editarlas cambia las que se generen despues (ver su `README.md`).
- `api.web` no usa `domain.model` (lo verifica `ArchitectureTest`): usa DTOs de vista y formulario.
- Limites: sin relaciones ni filtros; un `Boolean?` se guarda como `false` si no se marca; las fechas con hora se
  editan en UTC y con precision de segundos.
- Pruebas de punta a punta (Playwright, no forman parte de `mvn verify`): `task e2e_install` una vez y `task e2e`
  (sin Task: `cd e2e && npm ci && npm run install-browsers && npm test`). Levanta la app con el perfil `local` en el
  puerto 8089. Con `persistence` u otra infraestructura hace falta Docker (usa `compose.yml`; los contenedores quedan
  levantados), o `DB_URL` apuntando a una base propia. `BASE_URL` prueba una instancia ya levantada.

#end
#set( $apiCaps = ",${capabilities}," )
#if( $apiCaps.contains(",graphql,") )
${symbol_pound}${symbol_pound} GraphQL

Adaptador de entrada en `api/graphql`: llama a los mismos casos de uso que REST y no lleva logica de negocio. El contrato
(`src/main/resources/graphql/*.graphqls`) se escribe a mano y es la fuente de verdad. Endpoint `POST /graphql`.

#if( $includeSample == "true" )
- Ejemplo: `sampleItems(page, size)` (paginada), `sampleItem(id)` y `createSampleItem(input)`; sus tests usan `GraphQlTester`.
#else
- Sin ejemplo: el esquema trae solo `Query._service` para que arranque; reemplazalo por las consultas reales.
#end
- Errores: `extensions.code` es el mismo codigo de negocio que el `errorCode` de REST; un error inesperado sale generico
  (`INTERNAL_SERVER_ERROR`), sin mensaje ni traza. Lo aporta `graphql-spring-boot-starter`.
- Limites de consulta: `app.infra.graphql.max-depth` (10) y `max-complexity` (200).
- GraphiQL solo con el perfil `local`; con `production` la introspeccion y GraphiQL quedan apagados.
- Seguridad: `/graphql` pasa por la misma cadena HTTP que `/api/**` (mismo Bearer o API key).
- `@BatchMapping` evita el N+1 en campos que cargan una relacion (ver el README del starter).

#end
#if( $apiCaps.contains(",grpc,") )
${symbol_pound}${symbol_pound} gRPC

Adaptador de entrada en `api/grpc`: llama a los mismos casos de uso que REST y no lleva logica de negocio. El contrato
(`src/main/proto/*.proto`) es la fuente de verdad: `protobuf-maven-plugin` genera mensajes y stubs en el build, en el paquete
`${package}.proto` (no se versiona ni se edita).

#if( $includeSample == "true" )
- Ejemplo: `sample_item.proto` con `GetSampleItem`, `ListSampleItems` y `CreateSampleItem`; el test levanta servidor y canal
  en proceso (sin red).
#else
- Sin ejemplo: `ping.proto` es un contrato minimo valido; reemplazalo por el del servicio real.
#end
- Puerto propio `GRPC_PORT` (9090 por defecto), distinto del HTTP; reflection solo fuera de `production`
  (`grpcurl -plaintext localhost:9090 list`).
- Errores: `Status` + `ErrorInfo` con `reason` igual al `errorCode` de REST; lo no mapeado sale `INTERNAL` sin detalle.
- Autenticacion: con `jwt-auth`, `jwt-resource` u `oidc-auth` el interceptor del starter valida el Bearer de la metadata
  `authorization` (sin token, `UNAUTHENTICATED`). Sin ellas, **el puerto gRPC queda sin autenticacion** (la API key de
  `security` solo protege HTTP).
- Contenedor: gRPC necesita HTTP/2 de punta a punta. Cloud Run publica un solo puerto por contenedor, asi que el puerto 9090
  no queda expuesto; para servir gRPC en el puerto HTTP hay que usar el modo servlet (`spring.grpc.server.servlet.enabled=true`
  y la dependencia `io.grpc:grpc-servlet-jakarta`, que este servicio no trae). En Kubernetes el `Service` ya publica 9090.

${symbol_pound}${symbol_pound}${symbol_pound} Cliente REST o gRPC por configuracion

El puerto de salida del dominio no cambia; hay un adaptador por transporte y una propiedad por cliente elige cual se registra.
No se genera un cliente de ejemplo: se agrega cuando hay un servicio con quien hablar.

```java
@Component
@ConditionalOnProperty(prefix = "app.clients.pagos", name = "transport", havingValue = "rest", matchIfMissing = true)
class PagosRestAdapter implements PagosPort {
    // @HttpExchange sobre RestClient
}

@Component
@ConditionalOnProperty(prefix = "app.clients.pagos", name = "transport", havingValue = "grpc")
class PagosGrpcAdapter implements PagosPort {
    PagosGrpcAdapter(GrpcChannelRegistry registry) {
        this.stub = PagosGrpc.newBlockingStub(registry.channel("pagos"));
    }
}
```

```yaml
app.clients.pagos.transport: grpc
app.infra.grpc.client.channels.pagos.address: pagos:9090
```

El cliente gRPC ya lleva `x-request-id`, el token y un deadline por defecto (`app.infra.grpc.client.default-deadline`). Ver el
README de `grpc-spring-boot-starter`.

#end
#if( $apiCaps.contains(",saga,") )
${symbol_pound}${symbol_pound} Saga

Orquestacion embebida de `saga-spring-boot-starter`: una maquina de estados guardada en PostgreSQL (`saga_instances` y
`saga_step_log`, migracion `V5__create_saga_tables.sql`) que ejecuta pasos, compensa en orden inverso y reintenta con backoff.
Sin infraestructura nueva; las sagas se declaran como beans `SagaDefinition` y se inician con `SagaOrchestrator.start`
(idempotente por `businessKey`).

#if( $includeSample == "true" )
- Ejemplo: `SampleItemSagaConfig` define `sample-item-onboarding` (crear el item y validar el limite de cantidad; si el segundo
  paso falla, se compensa el primero). `SampleItemSagaIntegrationTest` prueba el camino feliz y la compensacion contra
  PostgreSQL (Testcontainers).
#else
- Sin ejemplo: solo dependencia, migracion y propiedades `app.infra.saga.*`; declara tus `SagaDefinition` donde corresponda.
#end
- Los pasos y compensaciones deben ser idempotentes (otro trabajador puede re-ejecutarlos): usa `SagaContext.idempotencyKey()`.
- Propiedades `app.infra.saga.*`: `poll-interval`, `batch-size`, `lease`, `max-attempts`, `initial-backoff`, `max-backoff`.
- Para publicar eventos desde un paso, combinala con `outbox`. No se combina con `module-schemas`.
- Ver el README de `saga-spring-boot-starter` (pivote, esperas con senal, sagas `FAILED`).

#end
#if( $apiCaps.contains(",jobs,") )
${symbol_pound}${symbol_pound} Jobs

Cola de trabajos de `jobs-spring-boot-starter` en PostgreSQL (tabla `jobs`, migracion `V6__create_jobs_table.sql`): reclama con
`FOR UPDATE SKIP LOCKED` y lease, ejecuta el handler fuera de la transaccion, reintenta con backoff y retoma el trabajo de un
worker que murio. Los tipos de trabajo se declaran como beans `JobHandler` y se encolan con `JobQueue.enqueue` (idempotente por
tipo + `dedupeKey`).

- El handler debe ser idempotente: usa `JobContext.idempotencyKey()` hacia terceros. El `lease` debe superar su duracion maxima.
- Propiedades `app.infra.jobs.*`; los `FAILED` se listan con `JobQueue.stuck()` y se reencolan con `retry(id)`. No se combina con `module-schemas`.
#end
#if( $apiCaps.contains(",eventsourcing,") )
${symbol_pound}${symbol_pound} Event Sourcing

Almacen de eventos de `eventsourcing-spring-boot-starter` en PostgreSQL (tabla `event_store`, migracion `V8__create_event_store.sql`):
`rehydrate` reconstruye el estado y `append` exige la version leida.

- Declara un bean `EventType` versionado por evento (`order.placed.v1`). Un evento guardado no se edita.
- `ConcurrentAppendException`: releer y decidir de nuevo, o responder 409.
- CQRS: los comandos escriben eventos; las consultas leen una proyeccion aparte. No se combina con `module-schemas`.
#end
#if( $apiCaps.contains(",webhook,") )
${symbol_pound}${symbol_pound} Webhook

Recepcion de webhooks de `webhook-spring-boot-starter`: `POST /webhooks/{proveedor}` con HMAC-SHA256 sobre los bytes crudos, tolerancia de
reloj contra replays y guardado idempotente (proveedor + id de evento, tabla `webhook_events`, migracion `V7__create_webhook_tables.sql`)
antes de responder 200.

- Sin proveedores en `app.infra.webhook.providers` no se expone ningun endpoint; el secreto sale de Secret Manager.
- Procesa desde `WebhookInbox.pending()` (por ejemplo desde un `JobHandler` si tambien elegiste `jobs`), no dentro de la peticion. No se combina con `module-schemas`.
#end

${symbol_pound}${symbol_pound} Convenciones HTTP

- **Cache-Control:** por defecto no se cachea. Solo los datos de referencia que toleran atraso (un catalogo) declaran
  `CacheControl.maxAge(Duration.ofSeconds(60)).cachePrivate()` en su respuesta. Lo que el usuario edita y vuelve a leer, nunca.
- **Reintentos:** el alta del ejemplo acepta `Idempotency-Key` (UUID): el id sale de la clave, asi que repetir la peticion
  devuelve el mismo item. Para operaciones con efectos (un checkout), usar `IdempotencyStore` con persistence o Redis.
- **Concurrencia:** el recurso con version responde `ETag` (`ETags.of(version)`, del starter de errores) y exige
  `If-Match` al modificar (`ETags.requireVersion`: 428 sin header, 400 si no es una version; el 412 es una excepcion propia).

#set( $scaleDoc = ",${capabilities}," )
#if( $scaleDoc.contains(",scale-local,") )
${symbol_pound}${symbol_pound} Escalado en local

`task scale_up` construye la imagen y levanta nginx con dos instancias en `http://localhost:8088`; `task load` corre k6
(`scale/smoke.js`, a reemplazar por el recorrido real) y `task scale_down` baja todo. `LB=` elige el reparto
(`scale/nginx/upstream-*.conf`) y `API_CPUS=` la CPU por instancia. Antes: `task local-down`, usan los mismos puertos.

- Las instancias no pueden guardar estado en memoria: sesion, cache y colas van a la base, Redis o el broker.
- Tareas programadas: correrian en las dos instancias; usar un lock distribuido.
#if( $scaleDoc.contains(",web-ui,") )
- La web usa sesion en memoria: el reparto por defecto es `ip-hash` (sesion pegajosa). Para repartir libre, mover la sesion a Redis.
#end

#end
${symbol_pound}${symbol_pound} Arrancar

```bash
task run          # perfil local + dependencias de compose.yml (spring-boot-docker-compose)
task run_tc       # alternativa: dependencias vía Testcontainers (TestApplication)
task test         # formatea (Spotless) y corre todo, incluido ArchitectureTest
```

Sin Task instalado: `make run`, `make test`, `make format`. `/actuator/health` debe responder `UP`.

${symbol_pound}${symbol_pound} Qué trae el entorno

| Archivo | Para qué |
|---|---|
| `.platform.json` | Manifiesto: capacidades, paquete, imagen. Permite regenerar/auditar drift |
| `Taskfile.yml` / `Makefile` | Comandos comunes (`IMAGE_NAME` configurable en `build_image`/`push_image`) |
| `compose.yml` | Dependencias locales según capacidades |
| `src/test/.../TestcontainersConfig` | Mismas dependencias para tests (`@ServiceConnection`) |
| `ArchitectureTest` | ArchUnit + Taikai: hexagonal, sin `@Autowired` en campos, sin ciclos |
| `deployment/base` | kustomize (ConfigMap, Deployment no-preemptible, Service) |
| `render.yaml` | Blueprint de Render para pruebas (usa `PORT`) |
| `.github/workflows/ci.yml`, `renovate.json`, `.sdkmanrc`, `.mise.toml` | CI, actualización de dependencias, JDK+Maven (`.sdkmanrc` para Linux/Mac con SDKMAN, `.mise.toml` para Windows con mise) |

Cobertura JaCoCo por capa (domain 90 / application 80 / infrastructure 60 / api 70) en modo advertencia
(`haltOnFailure=false`): pasar a `true` cuando el servicio tenga cobertura real.

**Dependencias del ecosistema:** `platform-parent`, el BOM y los starters se leen de GitHub Packages (privado). Definir `GH_PACKAGES_USER` y `GH_PACKAGES_TOKEN` (token clasico con `read:packages`); `.mvn/settings.xml` ya trae el repositorio. Detalle en `docs/PUBLICAR_Y_CONSUMIR.md` del monorepo del ecosistema.

**JDK en Windows (sin WSL):** instalar [mise](https://mise.jdx.dev) (`winget install jdx.mise`) y correr
`mise install` en la raíz del servicio. En IntelliJ 2026.1+ el plugin
[Mise](https://plugins.jetbrains.com/plugin/24904-mise) debería fijar el SDK del proyecto desde la config
de mise. Sin probar todavía: si no detecta `.mise.toml` (con punto), elegir el JDK a mano en
Project Structure → SDK (`%LOCALAPPDATA%\mise\installs\java\`).

**Autenticacion (`jwt-auth`):** si se genero con esa capacidad, `POST /api/auth/login` devuelve el access token en el cuerpo y el refresh token en la cookie `refresh_token` (HttpOnly, SameSite=Strict, Path=/api/auth). `POST /api/auth/refresh` exige esa cookie y el header `X-Requested-With`. `GET /api/auth/me` y el resto de `/api/**` piden `Authorization: Bearer`. `POST /api/auth/register` solo existe con `app.auth.registration-enabled=true` (activo en el perfil `local`). Fuera de `local` definir `JWT_SECRET` (minimo 32 bytes): en Render lo genera el blueprint; en Kubernetes sale del Secret `<servicio>-secrets` (clave `JWT_SECRET`), que no se versiona: `kubectl create secret generic <servicio>-secrets --from-literal=JWT_SECRET="$(openssl rand -base64 48)"`. Con `persistence`, el mismo Secret lleva tambien `DB_USERNAME` y `DB_PASSWORD` (`--from-literal=DB_USERNAME=... --from-literal=DB_PASSWORD=...`): sin ellos el servicio usaria los defaults de desarrollo.

**Front Angular (`spa`):** vive en `frontend/` (Angular 22, Tailwind 4, Vitest). `mvn verify` descarga Node 24.15, hace `npm ci`, corre los tests de Angular, compila y copia el resultado a `static/` dentro del jar; `-Dskip.frontend=true` lo saltea. Para desarrollar el front con recarga en vivo: backend en el puerto 8080 (perfil `local`) y en otra terminal `cd frontend && npm start` (Node 24; `mise install` lo deja listo), que sirve en `http://localhost:4200` y reenvia `/api` al backend. El access token vive solo en memoria y la sesion sobrevive al reload por la cookie de refresh. Imagen: `mvn jib:dockerBuild`, o el `Dockerfile` multi-etapa (ver su cabecera). Si agregas una ruta en `frontend/src/app/app.routes.ts`, agregala tambien en `api/spa/AngularForwardController`. La autenticacion esta aislada en `AuthService` y los dos interceptores. El diseno (verde y turquesa, claro y oscuro con boton de tema) vive como tokens de color en `frontend/src/styles.css`. Un 403 de la API lleva a `/forbidden` y un 5xx al cargar datos a `/server-error` (`errorPageInterceptor`). No uses `/error` como ruta de Angular: es la ruta interna de Spring.
#set( $k8sCaps = ",${capabilities}," )
#if( !$k8sCaps.contains(",oidc-auth,") && !$k8sCaps.contains(",web-ui,") && !$k8sCaps.contains(",redis,") && !$k8sCaps.contains(",mongo,") && !$k8sCaps.contains(",kafka,") && !$k8sCaps.contains(",rabbitmq,") && !$k8sCaps.contains(",jms,") && !$k8sCaps.contains(",pubsub,") && !$k8sCaps.contains(",gcp-bigquery,") && !$k8sCaps.contains(",mail,") && !$k8sCaps.contains(",ai,") && !$k8sCaps.contains(",vectorstore,") && !$k8sCaps.contains(",rag,") )

**Kubernetes local (minikube + Skaffold):** `skaffold.yaml` y `deployment/local/` levantan el servicio en un minikube sin tocar `deployment/base` (GKE). Sirve para probar la imagen y los manifiestos antes de desplegar de verdad; los secretos son falsos y no valen para otro ambiente. Pasos: (1) Docker corriendo y `minikube start --driver=docker --container-runtime=docker --memory=2560 --cpus=2` (con el runtime `containerd`, que es el de por defecto, Skaffold no puede construir dentro de minikube); (2) comprobar que `kubectl config current-context` imprime `minikube`: Skaffold despliega en el contexto activo, aunque sea el de un cluster real; (3) `skaffold dev`, o en IntelliJ la configuracion "Develop on Kubernetes" de Cloud Code; el servicio queda en `http://localhost:8080`. Si solo cambias `frontend/`, Skaffold reutiliza la imagen anterior: borra su cache (`~/.skaffold/cache`) para reconstruirla. Este overlay solo se genera si el servicio no necesita infraestructura que no levanta (aparte de Postgres: Redis, Mongo, Kafka, un proveedor OIDC, etc.).
#end

#if( $k8sCaps.contains(",observability,") )
${symbol_pound}${symbol_pound} Observabilidad opcional (Grafana, Loki, Tempo, Prometheus)

La telemetria esta apagada por defecto. `OBSERVABILITY_ENABLED=true` enciende a la vez metricas, trazas y logs por OTLP.

| Destino | Como se arranca | Que hace falta |
|---|---|---|
| **Grafana local** (profile `observability` del compose) | `task run_obs` | Docker. Grafana en http://localhost:3000 (admin / admin) |
#if( $k8sCaps.contains(",obs-cloud,") )
| **Grafana Cloud** | `task run_cloud` | Variables de entorno de usuario: `GRAFANA_OTLP_ENDPOINT` (termina en `/otlp`), `GRAFANA_OTLP_INSTANCE_ID` y `GRAFANA_OTLP_TOKEN` |
#end

`task obs_up` / `task obs_down` suben y bajan solo la pila local; las demas dependencias siguen.
#if( $k8sCaps.contains(",obs-default-on,") )

Este servicio se genero con la **telemetria encendida por defecto** (`obs-default-on`): sin colector local veras avisos de exportacion; usa `task dev DESTINO=local` o `OBSERVABILITY_ENABLED=false`. Las pruebas la apagan.
#else

Por defecto la telemetria esta **apagada**: `OBSERVABILITY_ENABLED=true` la enciende.
#end
#if( $k8sCaps.contains(",obs-cloud,") )

- `run_cloud` arma la cabecera `Authorization` con `tools/grafana_auth.py` y activa el perfil `grafana-cloud` (`application-grafana-cloud.yml`). El token nunca se escribe en un archivo.
- En un servidor (por ejemplo Render): perfil `grafana-cloud`, `GRAFANA_OTLP_ENDPOINT` y `GRAFANA_OTLP_AUTH` (`Basic <base64 de instanceId:token>`, como variable secreta).
- Sin esas variables la app no arranca con ese perfil, a proposito.
#end
- Los logs salen por el appender de logback de `logback-spring.xml`; el starter de observabilidad le entrega la instancia de OpenTelemetry al arrancar (tambien con `spring.main.lazy-initialization`).

#end
${symbol_pound}${symbol_pound} Agregar un starter

Ver `catalog.json` en la raíz del monorepo `spring-boot-ecosystem-4x` para la
lista completa de starters disponibles y su prefijo de properties. Agregar la
dependencia al `pom.xml` (sin versión — la resuelve `platform-bom`) y las
properties bajo `app.infra.<starter>.*` en `application.yml`.

${symbol_pound}${symbol_pound}${symbol_pound} Si el servicio consume mensajería

Este esqueleto es REST-only: no genera ningún listener. Al agregar
`kafka-spring-boot-starter` o `pubsub-spring-boot-starter`, el listener NO se
escribe a mano — se extiende la clase base del starter
(`AbstractIdempotentKafkaListener<T>` / `AbstractIdempotentPubsubListener<T>`),
que ya resuelve idempotencia, deserialización, MDC, ack/nack y el manejo de
error. La subclase implementa solo `handle(...)` y `payloadType()`, y delega en
el caso de uso de `application/usecase` — nunca lleva lógica de negocio, igual
que un controller. Ver el README del starter correspondiente.

${symbol_pound}${symbol_pound} Agregar una entidad (CRUD completo)

```bash
task new_entity -- Alumno nombre:String edad:Integer email:String? fechaIngreso:LocalDate
# o sin Task: java tools/NewEntity.java Alumno nombre:String edad:Integer
```

Genera dominio, casos de uso, REST paginado (`/api/v1/alumnos`), JPA + migración Flyway (con `persistence`) y pruebas.
Tipos: String, Integer, Long, BigDecimal, Boolean, LocalDate, Instant, UUID; `?` al final = opcional; `--path=cursos` cambia el endpoint.
No pisa archivos existentes. Después: `task format` y `task verify`.

${symbol_pound}${symbol_pound} Pedidos `.http` para probar el servicio

La carpeta `http/` trae pedidos listos para IntelliJ (cliente HTTP integrado; tambien sirve la extension REST Client de VS Code, sin los scripts de guardado de token). Elegir el entorno `local` y apretar el boton verde de cada pedido.

#if( $includeSample == "true" )
- `http/api.http`: salud, OpenAPI y el CRUD de ejemplo. Guarda el id creado en `{{itemId}}`.
#else
- `http/api.http`: salud y OpenAPI.
#end
- `http/auth.http` (solo con `jwt-auth`): registro, login, `me`, refresh y logout. El login guarda el token en `{{token}}`.
- `http/http-client.env.json`: direccion y usuario de prueba del entorno `local`.

Orden: arrancar el servicio (perfil `local`), correr registro y login, despues el resto.

${symbol_pound}${symbol_pound} Perfiles, Flyway y login

| Perfil | Flyway | Login |
|---|---|---|
| `local` | carga `db/migration` + `db/seed` (datos de ejemplo, repetible e idempotente) y permite `clean` | se puede apagar |
| `test` | solo `db/migration` (sin datos de ejemplo) | segun la prueba |
| `production` | solo `db/migration`; `clean` prohibido; la validacion sigue activa | **no se puede apagar** |

#if( $includeSample == "true" )
- Datos de ejemplo: `src/main/resources/db/seed/R__seed_sample_item.sql`. Agregá los tuyos en esa carpeta (solo con perfil local).
#else
- Datos de ejemplo: agregalos en `src/main/resources/db/seed/` (solo con perfil local).
#end
- Rehacer la base local: `task db_reset`.
- Apagar el login (solo desarrollo): `AUTH_ENABLED=false` o `app.auth.enabled=false`. La API queda abierta y no existen `/api/auth/*`.
  Con el perfil `production` o `prod` el servicio **no arranca** si el login está apagado.

${symbol_pound}${symbol_pound} Arquitectura
- `task arch_check`: capas y limites, sin IA. Los mismos tests corren en `task verify`.
- `task arch_review`: `arch_check` y despues el agente `arch-reviewer` (requiere Claude Code, consume tokens).
#if( $capabilities.contains("modules") )
- Organizado por modulos: `task new_entity -- Curso titulo:String --module=cursos`.
#end
