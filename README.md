# spring-boot-ecosystem-4x

Ecosistema de starters y archetype para microservicios Spring Boot 4.1 / Java 25 (hexagonal, GCP).
20 starters, `platform-bom`, `platform-parent` y `microservice-hexagonal-archetype`. Repo privado.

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
   `capabilities`: ids de `catalog.json` más las opciones `web-ui` (interfaz Thymeleaf + HTMX con login; definir `WEB_PASSWORD`) y `mail`. Dentro del servicio: `task format` y luego `task test`
   (sin Task: `make format` / `make test`). `.platform.json` guarda las capacidades elegidas.
4. **Con Claude Code** (entrevista guiada, agente `platform-architect` y `/new-service`):
   ```bash
   bash claude/install.sh      # copia agente y comando a ~/.claude; repetir tras cada git pull
   ```
   Las rutas del agente son absolutas (`C:\Users\CFOTech\IdeaProjects\spring-boot-ecosystem-4x`). Si clonás en
   otro lado, editar `claude/agents/platform-architect.md` (y reinstalar) o clonar en esa ruta.
   El framework de agentes general está en `wat-agents-framework`.
5. **Imágenes y pruebas en Render:** `task push_image` publica con `IMAGE_NAME` configurable (requiere
   `docker login` previo) y `render.yaml` del servicio apunta a esa imagen. Render inyecta `PORT`.

## Documentación

- `docs/specs/SDD-001-devex-layer.md` — qué genera el archetype y cómo se verificó.
- `docs/STARTER_CONTRACT.md` — contrato para construir un starter nuevo.
- `catalog.json` — fuente de verdad de capacidades, dependencias compañeras y compose.
- `docs/adr/` — decisiones de arquitectura.
