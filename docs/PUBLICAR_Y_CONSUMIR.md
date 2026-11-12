# Publicar y consumir el ecosistema (GitHub Packages)

Los artefactos (`platform-parent`, `platform-bom`, los starters y el archetype) se publican en **GitHub Packages**
del repo (privado). Tu `~/.m2` queda como caché: Maven baja ahí lo que necesita una vez.

## Publicar una versión

```bash
git tag v2.1.0
git push origin v2.1.0
```

El workflow `.github/workflows/publish.yml` corre en GitHub: ajusta la versión con `tools/set_version.py`, compila,
corre todos los tests y hace `mvn deploy`. No hace commit: el repo sigue en `-SNAPSHOT`.
Si un test falla, no se publica nada.

## Consumir desde un servicio generado

El archetype genera `.mvn/settings.xml` y `.mvn/maven.config` (sin secretos). Solo hace falta definir dos variables
de entorno, con un **token clásico** de GitHub que tenga el permiso `read:packages`
(GitHub Packages no admite tokens de granularidad fina para Maven; confirmalo al crearlo):

| Variable | Valor |
|----------|-------|
| `GH_PACKAGES_USER` | tu usuario de GitHub |
| `GH_PACKAGES_TOKEN` | el token (Windows: `setx GH_PACKAGES_TOKEN ...`, y reabrir la terminal / IntelliJ) |

Maven resuelve el `parent` (`platform-parent`) **solo** con repositorios del `settings.xml`, nunca con los del `pom`:
por eso el archivo `.mvn/settings.xml` es obligatorio y `.mvn/maven.config` lo activa (`-s .mvn/settings.xml`).
Ojo: ese `-s` reemplaza tu `~/.m2/settings.xml` para ese proyecto. En `maven.config` la opción y su valor van en **líneas separadas** (`-s` / `.mvn/settings.xml`); en una sola línea Maven no encuentra el archivo.

## Generar un servicio desde el repositorio remoto

```bash
mvn -s <settings.xml con el repo del ecosistema> archetype:generate \
  -DarchetypeGroupId=com.nacionservicios.emv -DarchetypeArtifactId=microservice-hexagonal-archetype \
  -DarchetypeVersion=2.1.0 -DgroupId=... -DartifactId=... -Dcapabilities=core,errors,...
```

## Docker y CI

- **Imagen:** `mvn jib:dockerBuild` (no necesita contenedor de build). El `Dockerfile` multi-etapa también funciona ahora:
  `docker build --build-arg GH_PACKAGES_USER=<usuario> --secret id=GH_PACKAGES_TOKEN,env=GH_PACKAGES_TOKEN .`
  El token viaja como secreto de BuildKit y no queda en la imagen.
- **CI del servicio:** crear en su repo el secreto `PACKAGES_TOKEN` (el mismo token). `GITHUB_TOKEN` del workflow no alcanza
  para leer paquetes de *otro* repo salvo que se le dé acceso al paquete.

## Pasar al Artifactory/Nexus del banco más adelante

Cambiar la `<url>` y el `<id>` en `platform-parent/pom.xml` (`distributionManagement`) y en `.mvn/settings.xml` de la plantilla.
Nada más del ecosistema depende de GitHub.
