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
3. Archetype `spa`: front, perfil Maven, controller de reenvío.
4. Integración: catalog, `render.yaml`, `Dockerfile`, README, agente `platform-architect`, prueba end-to-end generando un proyecto.

## 8. Hallazgos durante la fase 1
- Los `excluded-paths` por defecto del filtro api-key (`security`) no llevan `/` inicial y no excluyen ninguna ruta real (verificado con una sonda). Falla del lado seguro. **Corregido (2026-11-12)**: defaults con `/` inicial y normalización de patrones configurados sin `/`, con 4 tests nuevos.
- El filtro JWT deja la autenticación en el `SecurityContext` como lo hace el filtro api-key; la integración con una `SecurityFilterChain` de Spring Security corresponde a la fase 2.
- Bug propio hallado en la fase 2: `deleteDir()` de Groovy no borra archivos sueltos; el script post-generación dejaba `WebSecurityConfig` en servicios sin `web-ui` (dos cadenas de seguridad). Corregido con `removePath`.
- El filtro JWT se registra solo dentro de la `SecurityFilterChain` (`FilterRegistrationBean` deshabilitado en el servicio): como filtro de servlet además correría fuera de la cadena y perdería el contexto.
- El registro usa `persist` y no `save`: con id derivado del username, `merge` pisaría en silencio la contraseña de un usuario existente si dos registros concurrentes pasan la verificación previa.
- Limitaciones conocidas: el login no iguala el tiempo de respuesta entre usuario inexistente y contraseña errónea; sin bloqueo por intentos fallidos ni revocación de refresh tokens.
- No verificado: `jwt-auth` junto a `observability` con tracing activo, y la imagen Docker del servicio generado.
