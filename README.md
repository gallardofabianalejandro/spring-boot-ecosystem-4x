# spring-boot-ecosystem-4x

Ecosistema de starters y archetype para microservicios Spring Boot 4.2 / Java 25 (hexagonal, GCP).
24 starters, `platform-bom`, `platform-parent` y `microservice-hexagonal-archetype`. Repo privado.

## Hacerlo funcionar en otra máquina

1. **Requisitos:** JDK 25 (Temurin), Maven 3.9+, Docker (para Testcontainers y `compose.yml` de los servicios),
   git. Opcionales: [Task](https://taskfile.dev) (los servicios también traen `Makefile`) y Claude Code.
2. **Clonar y compilar todo** (instala BOM, parent, starters y archetype en tu `~/.m2`):
   ```bash
   git clone https://github.com/gallardofabianalejandro/spring-boot-ecosystem-4x.git
   cd spring-boot-ecosystem-4x
   export JAVA_HOME=<ruta al JDK 25>      # PowerShell: $env:JAVA_HOME = "..."
   mvn -B clean install                   # los tests con Testcontainers necesitan Docker corriendo
   ```
   Los servicios generados resuelven `platform-parent`/`platform-bom` desde `~/.m2`: sin este paso no compilan.
3. **Generar un servicio** (sin Claude Code):
   ```bash
   mvn -B archetype:generate \
     -DarchetypeGroupId=com.nacionservicios.emv -DarchetypeArtifactId=microservice-hexagonal-archetype \
     -DarchetypeVersion=2.0.0-SNAPSHOT -DgroupId=com.acme -DartifactId=mi-servicio \
     -Dversion=0.1.0-SNAPSHOT -Dpackage=com.acme.miservicio \
     -Dcapabilities="core,errors,observability,openapi,persistence,redis" \
     -DimageName=<usuario>/mi-servicio -DinteractiveMode=false
   ```
   `capabilities`: ids de `catalog.json` más las opciones `web-ui` (interfaz Thymeleaf + HTMX con login; el selector pregunta el modo: usuario fijo con `WEB_PASSWORD`, `web-ui-users` con usuarios en base, o `web-ui-hybrid` con pantallas por sesion y `/api/**` con JWT; ver SDD-006) `mail` y `jwt-auth` (usuarios, registro, login y refresh con JWT; requiere `persistence` y `JWT_SECRET`; excluyente con `web-ui`) `jwt-resource` (servicio que solo valida tokens HS256 emitidos por otro: sin login ni usuarios; `JWT_SECRET` compartido; requiere `includeSample=false`; excluyente con `jwt-auth`, `oidc-auth`, `web-ui`, `spa` y `security`) `oidc-auth` (login estándar OIDC: el servicio valida tokens de un proveedor externo; Keycloak solo en local, `OIDC_ISSUER_URI` fuera de local; excluyente con `jwt-auth` y `web-ui`) y `bootui` (consola local de desarrollo, solo perfiles dev/local) y `spa` (front Angular 22 + Tailwind 4; requiere `jwt-auth` u `oidc-auth`; con `oidc-auth` usa Authorization Code + PKCE) `graphql` y `grpc` (adaptadores de entrada además de REST sobre los mismos casos de uso, ADR-019; con `includeSample=true` traen un ejemplo con tests; no se combinan con `web-ui` salvo `web-ui-hybrid`; gRPC solo se autentica con `jwt-auth`, `jwt-resource` u `oidc-auth` y usa el puerto propio `GRPC_PORT`, 9090). Dentro del servicio: `task format` y luego `task test`
   (sin Task: `make format` / `make test`). `.platform.json` guarda las capacidades elegidas.
   `includeSample` (`true` por defecto, el modo interactivo lo pregunta): con `-DincludeSample=false` el servicio nace sin el CRUD de
   ejemplo `SampleItem` (ni su pantalla Items, ni su e2e), compila y pasa `mvn verify`; la primera entidad se crea con `task new_entity`.
   Ver SDD-009.
   Con `web-ui`, `task new_entity -- Alumno nombre:String --ui=thymeleaf` genera además las pantallas (listado, formulario y
   detalle) desde `maquetas/thymeleaf/` del servicio, y el servicio trae una suite Playwright (`task e2e`). Ver SDD-010.
4. **Con Claude Code** (entrevista guiada, agente `platform-architect` y `/new-service`):
   ```bash
   bash claude/install.sh      # copia agente y comando a ~/.claude; repetir tras cada git pull
   ```
   Las rutas del agente son absolutas (`C:\Users\CFOTech\IdeaProjects\spring-boot-ecosystem-4x`). Si clonás en
   otro lado, editar `claude/agents/platform-architect.md` (y reinstalar) o clonar en esa ruta.
   El framework de agentes general está en `wat-agents-framework`.
5. **Imágenes y pruebas en Render:** `task push_image` publica con `IMAGE_NAME` configurable (requiere
   `docker login` previo) y `render.yaml` del servicio apunta a esa imagen. Render inyecta `PORT`.

## Diagramas (abrir el .html en el navegador)

- `docs/diagrams/01-jerarquia.html` — jerarquía de artefactos: parent, BOM, starters, archetype, agente y servicio generado.
- `docs/diagrams/02-combinaciones.html` — combinaciones de capacidades según el tipo de aplicación.
- `docs/diagrams/03-formas-de-uso.html` — crear un servicio, pedir una capacidad que no existe y modificar uno existente.

## Documentación

- `docs/PUBLICAR_Y_CONSUMIR.md` — cómo se publica el ecosistema en GitHub Packages y cómo lo consumen los servicios.
- `docs/specs/SDD-001-devex-layer.md` y `SDD-002-web-ui-mail-render.md` — qué genera el archetype y cómo se verificó.
- Recetas en `docs/guia/`: `SERVICIO_CON_EVENTOS.md`, `RECETA_CQRS_EVENT_SOURCING.md`, `RECETA_BFF_COMPOSICION_DE_LECTURAS.md` (lecturas sin N+1, hilos virtuales, falla parcial), `RECETA_READ_MODEL_POR_EVENTOS.md` (Inbox + `ReadModelRepository`) y `RECETA_PUBSUB_RABBITMQ.md` (fanout, cola por suscriptor, cola de muertos).
- `docs/STARTER_CONTRACT.md` — contrato para construir un starter nuevo.
- `catalog.json` — fuente de verdad de capacidades, dependencias compañeras y compose.
- `docs/adr/` — decisiones de arquitectura.
