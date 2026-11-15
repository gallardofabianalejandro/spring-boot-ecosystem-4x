# SDD-004 — Capacidades `spa` (Angular + Tailwind) y `jwt-auth`

Estado: APROBADO (2026-11-12), decisiones de la sección 5 cerradas. Continúa SDD-002 (que dejó `spa` como opción futura).
Stack: Java 25 / Boot 4.1.x / Maven. Referencia: `progen` (sivaprasadreddy), generador de proyectos Spring Boot.

## 1. Objetivo
Poder generar un servicio con front SPA Angular + Tailwind y autenticación JWT (login, registro, refresh),
manteniendo la arquitectura hexagonal del archetype. Hoy solo existe `web-ui` (Thymeleaf + HTMX + Pico CSS).

## 2. Qué se toma de progen
| Tema | progen | En este ecosistema |
|------|--------|--------------------|
| Front | Angular 22, Tailwind 4, FontAwesome, Vitest, Prettier en `frontend/` | Igual, en `frontend/` del servicio |
| Build | `frontend-maven-plugin` 2.0.2, Node 24.15.0, npm 11.6.2 | Igual, en un perfil Maven para poder saltearlo (`-Dskip.frontend`) |
| Servido | `AngularForwardController` reenvía rutas del SPA a `index.html` | En `api/web`, sin lógica de negocio |
| JWT | jjwt, `JwtFilter`, `TokenHelper`, `/api/auth/{login,refresh,me}`, refresh en cookie | Ver sección 3 |
| Páginas | home, login, registro, dashboard, perfil; guard e interceptors (auth, refresh) | Igual, sin el módulo de usuarios de ejemplo |

## 3. Alcance
- **Capacidad `jwt-auth`**: usuarios con registro y login, access token corto en header `Authorization: Bearer`,
  refresh token en cookie `HttpOnly`, `/api/auth/me`.
  - Starter nuevo `jwt-spring-boot-starter`: firma/validación de tokens, filtro, properties `app.infra.jwt.*`.
    Librería: Nimbus de Spring Security (ya viene con Boot, sin dependencia externa que versionar).
  - Archetype: dominio `User` y puertos, casos de uso `RegisterUser`/`Login`/`RefreshToken`, adaptador JPA en
    `infrastructure/persistence`, controller en `api/rest`, migración Flyway de la tabla de usuarios.
  - Hash de contraseñas con BCrypt. Sin secreto de firma por defecto: `JWT_SECRET` es obligatorio fuera del perfil
    `local` (mismo criterio que `WEB_PASSWORD`).
- **Capacidad `spa`**: requiere `jwt-auth` y `persistence`. Genera `frontend/`, el controller de reenvío, el perfil
  Maven del build de front y el proxy de desarrollo (`ng serve` contra el backend).
- `catalog.json`: ambas capacidades; `spa` con `conflictsWith: ["web-ui"]` (las dos definen la cadena de seguridad web).
- `render.yaml` y `Dockerfile`: el build de front corre dentro de la imagen; verificar tamaño y tiempo.

## 4. Fuera de alcance
React/Vue, SSR de Angular, OAuth2/OIDC, roles y permisos más allá de `USER`/`ADMIN`, recuperación de contraseña,
MFA, revocación de refresh tokens (lista negra), módulo de administración de usuarios.

## 5. Decisiones tomadas
1. **Librería JWT:** Nimbus (Spring Security). No jjwt; el código de progen se adapta, no se copia.
2. **Refresh token:** cookie `HttpOnly` + `SameSite=Strict`. El access token (corto) viaja en el header. CSRF solo
   se refuerza en `/api/auth/refresh`.
3. **Autenticación: un solo mecanismo activo por vez, elegido por configuración.** Property única
   `app.infra.security.mode` con valores `api-key` o `jwt` (default `api-key`, compatible con lo actual).
   - Con `mode=api-key` se registra `ApiKeyAuthFilter` (sigue exigiendo `api-key.enabled=true`, sin cambios) y no
     se registra nada de JWT.
   - Con `mode=jwt` se registra el filtro JWT y no el api-key.
   - Un valor inválido hace fallar el arranque. Nunca hay dos filtros de autenticación a la vez.
   - `spa` fuerza `mode=jwt`. El switch vive en el starter `security`; `jwt-spring-boot-starter` queda
     condicionado a `mode=jwt`.
4. **Registro de usuarios:** abierto en el perfil `local`, desactivado por defecto en producción
   (`app.jwt.registration.enabled`). En producción los usuarios los crea un administrador.

## 6. Criterios de aceptación
1. Sin `spa`/`jwt-auth` el servicio generado es idéntico al actual (sin `frontend/`, sin Node en el build).
2. `jwt-auth`: `mvn verify` en verde con `ArchitectureTest`; `mode=api-key` y `mode=jwt` activan cada uno
   solo su filtro (test de contexto para ambos y para un valor inválido); registro, login, refresh y `/me` con tests
   `@WebMvcTest` y de integración con Testcontainers; token vencido o alterado devuelve 401.
3. La app no arranca en producción sin `JWT_SECRET`.
4. `spa`: `mvn verify` construye el front y `ng test` (Vitest) pasa; la jar sirve `/` y reenvía rutas del SPA;
   login desde el navegador contra el backend real.
5. Idempotencia y estado: los tokens no dependen de memoria del proceso (el servicio puede reiniciar sin perder sesiones).
6. TDD (RED→GREEN→REFACTOR) en el código de producción nuevo del backend.

## 7. Fases
1. `jwt-spring-boot-starter` + switch `app.infra.security.mode` + tests. **HECHA (2026-11-12)**: 29 tests en el starter JWT y 12 en `security`, reactor verde (sin los 3 módulos que usan Docker, que no dependen de `security`). Pendiente de esta fase: ninguno.
2. Archetype `jwt-auth`: dominio, casos de uso, persistencia, controller, migración. **HECHA (2026-11-12)**: servicio generado con `core,errors,observability,openapi,security,persistence,jwt-auth`: 38 tests sin Docker (13 de la cadena de seguridad real + controllers, 4 de registro, 11 del caso de uso, 7 reglas ArchUnit, Taikai, 2 del controller de ejemplo) y, con Postgres real por Testcontainers, `ApplicationContextTest` y 3 tests de flujo de punta a punta (registro, login, `/me`, refresh, duplicado que no pisa la contraseña, access token rechazado como refresh). Regresión: servicio por defecto 13 tests y `web-ui` 18 tests, sin archivos JWT. El archetype aborta con `web-ui`+`jwt-auth` o `jwt-auth` sin `persistence`.
3. Archetype `spa`: front, perfil Maven, controller de reenvío. **HECHA (2026-11-12)**: app Angular propia (home, login, registro, dashboard) sobre la configuración de build de progen; 25 tests Vitest; `mvn test` con el plugin real (Node 24.15 + npm ci + tests + build) y 41 tests de backend sin Docker; con Postgres real, `SpaServingIntegrationTest` (el jar sirve index.html y el bundle sin token, `/dashboard` se reenvía, `/api` exige token) y el flujo de auth. Verificado además a mano en un navegador real: registro, login, dashboard, recarga con sesión restaurada por la cookie HttpOnly (`/refresh` 200 + `/me` 200), logout y redirección a `/login?returnUrl=`. Regresión: por defecto 13 tests, `web-ui` 18, `jwt-auth` 38.
4. Integración: catalog, `render.yaml`, `Dockerfile`, README, agente `platform-architect`, prueba end-to-end generando un proyecto. **HECHA (2026-11-12)**: `JWT_SECRET` en `render.yaml` (generado por Render) y en Kubernetes desde un `Secret` `<servicio>-secrets` (nunca el ConfigMap); tareas `front_install/front_dev/front_test` en el `Taskfile`; manifiestos validados como YAML en las variantes por defecto, `jwt-auth` y `spa`. Imagen verificada con `mvn jib:dockerBuild` (450 MB): arranca en 15 s contra Postgres y sirve `index.html`, la ruta `/login`, `/api` con 401 sin token, registro 201 y login 200.

## 8. Hallazgos durante la fase 1
- Los `excluded-paths` por defecto del filtro api-key (`security`) no llevan `/` inicial y no excluyen ninguna ruta real (verificado con una sonda). Falla del lado seguro. **Corregido (2026-11-12)**: defaults con `/` inicial y normalización de patrones configurados sin `/`, con 4 tests nuevos.
- El filtro JWT deja la autenticación en el `SecurityContext` como lo hace el filtro api-key; la integración con una `SecurityFilterChain` de Spring Security corresponde a la fase 2.
- Bug propio hallado en la fase 2: `deleteDir()` de Groovy no borra archivos sueltos; el script post-generación dejaba `WebSecurityConfig` en servicios sin `web-ui` (dos cadenas de seguridad). Corregido con `removePath`.
- El filtro JWT se registra solo dentro de la `SecurityFilterChain` (`FilterRegistrationBean` deshabilitado en el servicio): como filtro de servlet además correría fuera de la cadena y perdería el contexto.
- El registro usa `persist` y no `save`: con id derivado del username, `merge` pisaría en silencio la contraseña de un usuario existente si dos registros concurrentes pasan la verificación previa.
- Limitaciones conocidas: el login no iguala el tiempo de respuesta entre usuario inexistente y contraseña errónea; sin bloqueo por intentos fallidos ni revocación de refresh tokens.
- No verificado: `jwt-auth` junto a `observability` con tracing activo, y la imagen Docker del servicio generado.

## 9. Hallazgos durante la fase 3
- Diseño propio, no copia de progen: su Angular guarda el access token en `localStorage` y depende de un módulo de usuarios que este backend no tiene (perfil, paginación, avatar). Aquí el token vive solo en memoria y la sesión se recupera con la cookie de refresh al arrancar (`provideAppInitializer`).
- La autenticación del front queda aislada en `AuthService` + `authInterceptor` + `refreshTokenInterceptor`: pasar a Keycloak/OIDC (fase 5) reescribe esos tres archivos y no las páginas.
- El `returnUrl` del login solo acepta rutas internas (evita redirección abierta); el access token solo se adjunta a `/api/` (nunca a otros orígenes).
- Bug propio en el `pom` generado: el `<skip>` de la ejecución `npm-test` pisaba el global y `-Dskip.frontend=true` fallaba. Corregido con la propiedad `skip.frontend.tests` y un perfil que se activa con `skip.frontend`.
- La validación del registro responde 422 (starter de errores), no 400; la página lo contempla.
- Boot creaba un usuario por defecto con contraseña aleatoria ("Using generated security password"); se declara un `UserDetailsService` vacío explícito porque las credenciales las valida `AuthUseCaseImpl`.
- Angular 22 exige Node 22.22.3 / 24.15 / 26: el Node 22.17 de la máquina no sirve; el plugin descarga 24.15 y `mise` lo fija para trabajar a mano.
- No verificado: la imagen Docker del servicio con `spa` (build no-alpine) y `ng serve` con el proxy a 8080; tests de componentes para login/dashboard/navbar: **agregados (2026-11-12)**, 13 pruebas (38 de Angular en total). Se escribieron después del código, como pruebas de caracterización; se comprobó que detectan fallos rompiendo a propósito la protección contra redirección abierta del login (fallaron exactamente las 3 pruebas de redirección externa).

## 10. Hallazgos durante la fase 4
- **El `Dockerfile` multi-etapa del archetype estaba roto para todos los servicios** (con o sin `jwt-auth`/`spa`): dentro del contenedor Maven no resolvía `platform-parent`, `platform-bom` ni los starters, que solo existían en el `~/.m2` local. Se detectó al intentar verificar la imagen de `spa`. **Resuelto (2026-11-12)** publicando el ecosistema en GitHub Packages (ver sección 11).
- `deployment/base` no definía `DB_USERNAME`/`DB_PASSWORD`: en producción un servicio con `persistence` habría usado los defaults `postgres/postgres` de `application.yml`. **Corregido (2026-11-12)**: con `persistence` el Deployment toma ambos del Secret `<servicio>-secrets` (junto con `JWT_SECRET` si hay `jwt-auth`); sin ninguna de las dos capacidades no se genera `env`. Verificado en cuatro variantes con YAML válido; el README explica cómo crear el Secret. No probado en un clúster real.
- El CI (`ci.yml`) no necesita cambios para `spa`: `mvn verify` ya instala Node vía `frontend-maven-plugin`. No hay caché de Node entre corridas (se descarga cada vez).

## 11. Publicación en GitHub Packages (2026-11-12)
Decisión: GitHub Packages del repo privado, publicado por un workflow al crear un tag `vX.Y.Z` (corre en GitHub, no en máquinas locales). Documentación operativa: `docs/PUBLICAR_Y_CONSUMIR.md`.
- `platform-parent` declara `distributionManagement`; el agregador raíz no se publica (`maven.deploy.skip`).
- `tools/set_version.py` (6 tests) fija la versión en los 34 archivos que la repiten a mano (poms, plantilla del servicio, `.platform.json`, `catalog.json`, agente); `mvn versions:set` no alcanza.
- Los servicios generados traen `.mvn/settings.xml` (sin secretos; usuario y token por variables de entorno `GH_PACKAGES_USER` / `GH_PACKAGES_TOKEN`) y `.mvn/maven.config`, porque Maven solo resuelve el `<parent>` con repositorios del `settings.xml`, nunca con los del `pom`. También `.dockerignore`.
- `Dockerfile`: el token viaja como secreto de BuildKit (`--secret id=GH_PACKAGES_TOKEN,env=...`).
- **Verificado por simulación, sin token**: copia del árbol con versión `2.0.0`, `mvn deploy` a un repositorio de archivos (28 artefactos: parent, BOM, 25 starters y archetype), servido por HTTP; generación del servicio desde ese repositorio con caché de Maven vacía; `mvn test` con caché vacía (32 tests, 32 descargas); `docker build` multi-etapa con el secreto (imagen de 448 MB, el token no queda en las capas).
- **Error propio atrapado por la simulación**: `-s .mvn/settings.xml` en una sola línea de `maven.config` se interpreta como un argumento con espacio inicial (`\ .mvn\settings.xml`) y Maven no encuentra el archivo; opción y valor van en líneas separadas.
- **NO verificado**: la autenticación real con GitHub (token clásico con `read:packages`, y que GitHub Packages acepte ese formato de `settings.xml`); el workflow `publish.yml` en GitHub (Java 25 en `setup-java`, tests con Testcontainers en el runner); el consumo desde el CI de otro repositorio (`PACKAGES_TOKEN`); IntelliJ leyendo `.mvn/maven.config`.
- Limitación: `-s` reemplaza el `~/.m2/settings.xml` del usuario para ese proyecto.
- Versionado: el repo sigue en `2.0.0-SNAPSHOT`; las versiones fijas existen solo como tags.

## 12. Fase 5 (local): OIDC estándar con Keycloak de pruebas (aprobada 2026-11-12)
Decisión de la usuaria/del usuario: todavía no se sabe cómo trabaja el banco, así que se prueba **algo estándar, en local**, sin atarlo al banco.
Por eso la capacidad se llama `oidc` (OpenID Connect genérico); Keycloak es solo el proveedor de pruebas (`docker-local/`).
- **Alcance:** modo `app.infra.security.mode=oidc` (servicio como *resource server* que valida tokens por `issuer-uri`);
  `oidc-spring-boot-starter` (convierte los roles del token, por defecto `realm_access.roles` de Keycloak, a `ROLE_*`);
  opción `oidc` del archetype (cadena de seguridad, `GET /api/me`, `GET /api/auth/config`); variante de `spa` con Authorization Code + PKCE
  (librería `oidc-client-ts`, sin Angular peer-deps), activada con `spa`+`oidc`.
- **Fuera de alcance:** el Keycloak o el proveedor del banco, validación de audiencia, registro de usuarios dentro de la app, gestión de roles,
  cualquier despliegue fuera de local.
- **Decisiones:** `oidc` es excluyente con `jwt-auth` y `web-ui`; no usa `persistence` (los usuarios viven en el proveedor);
  `spa` requiere `jwt-auth` u `oidc`; la URL del proveedor sale de una sola property (`app.oidc.issuer-uri`) y el front la lee del backend
  (`/api/auth/config`), sin recompilar para cambiarla. En modo OIDC los tokens los guarda la librería en `sessionStorage` (práctica estándar
  de SPA); el modo `jwt-auth` sigue guardándolos solo en memoria.
- **Criterios de aceptación:** (1) con `mode=oidc` no se registra ni el filtro api-key ni el JWT propio; (2) sin token la API responde 401 y con un
  token válido de Keycloak `/api/me` devuelve usuario y roles; (3) el login completo desde el navegador (redirección a Keycloak, PKCE, vuelta y
  logout) funciona contra el Keycloak local; (4) los servicios generados sin `oidc` no cambian; (5) todo con pruebas automáticas.

### Resultados de la fase 5 (2026-11-12)
- **Pruebas automáticas:** `oidc-spring-boot-starter` 17 (autoconfig, claims, converter); servicio generado con `oidc-auth` 7 pruebas de API (`OidcApiTest`) + ArchUnit; pantalla OIDC 13 pruebas Vitest.
- **Navegador real contra Keycloak 26.8.2 local:** usuario `user` entra con rol USER; token de cliente/administrador devuelve ADMIN,USER en `/api/me`; token adulterado → 401; logout termina también la sesión SSO de Keycloak.
- **Regresión del molde:** servicio básico, `web-ui`, `jwt-auth` y `spa`+`jwt-auth` regenerados y probados; combinaciones incompatibles (`oidc-auth` con `jwt-auth`/`web-ui`, `spa` sin ninguno) abortan la generación.
- **No verificado / limitaciones:** validación de audiencia; `spring.docker.compose.enabled=true` levantando Keycloak solo (las pruebas usaron `--spring.docker.compose.enabled=false`); proveedor real del banco; tokens en `sessionStorage` (riesgo XSS aceptado y documentado); sin bloqueo por intentos ni revocación en `jwt-auth`.

## 13. Fase 6 (implementada 2026-11-15, ventana validada solo por instanciación): selector de capacidades con ventana
Implementada: `tools/capability_rules.py` (reglas, 10 pruebas en `tools/test_capability_rules.py`) y `tools/new_service_ui.py` (ventana). Falta que una persona la use una vez de punta a punta.
Decisión original: no se hace todavía. Se retoma cuando una primera generación real desde GitHub Packages (`-DarchetypeVersion=2.0.1`) compile y arranque, o apenas otra persona sin Claude necesite generar servicios.
- **Qué es:** `tools/new_service_ui.py`, ventana `tkinter` (sin dependencias nuevas) que lee `catalog.json`.
- **Comportamiento:** casilleros por categoría; al tildar una capacidad marca las de `requires` (alternativas `a | b` se resuelven preguntando); las de `conflictsWith` quedan desactivadas con el motivo; campos de nombre y paquete; vista previa del comando; botón Generar que ejecuta `mvn archetype:generate` con `-Dcapabilities` y la versión publicada.
- **Pruebas:** las reglas (qué se marca y qué se bloquea) se prueban aparte, sin ventana. Hay que detectar si falta `tkinter` y avisar. La ventana la valida una persona.
- **Fuera de alcance:** página web con servidor (costo de alojar y asegurar; el despliegue del banco no está definido). Una página estática que solo arme el comando es una alternativa más barata y menos útil.
- **Riesgo:** el catálogo debe seguir siendo la única fuente de reglas; el selector no duplica ninguna.
