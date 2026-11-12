# SDD-004 — Capacidades `spa` (Angular + Tailwind) y `jwt-auth`

Estado: BORRADOR, pendiente de aprobación (2026-11-12). Continúa SDD-002 (que dejó `spa` como opción futura).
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
    Decisión pendiente: jjwt (como progen) o Nimbus de Spring Security (ya viene con Boot, una dependencia menos).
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

## 5. Decisiones abiertas
1. jjwt o Nimbus (ver sección 3).
2. Refresh token en cookie `HttpOnly` + `SameSite=Strict` (propuesta) frente a `localStorage`. La cookie evita robo
   por XSS; obliga a pensar en CSRF solo para `/api/auth/refresh`.
3. Convivencia con `security` (api-key): propuesta, compatibles — api-key para clientes máquina, JWT para
   usuarios; hay que definir el orden de los filtros y probarlo.
4. Registro abierto o solo por administrador. Propuesta: abierto en `local`, desactivado por defecto en producción.

## 6. Criterios de aceptación
1. Sin `spa`/`jwt-auth` el servicio generado es idéntico al actual (sin `frontend/`, sin Node en el build).
2. `jwt-auth`: `mvn verify` en verde con `ArchitectureTest`; registro, login, refresh y `/me` con tests
   `@WebMvcTest` y de integración con Testcontainers; token vencido o alterado devuelve 401.
3. La app no arranca en producción sin `JWT_SECRET`.
4. `spa`: `mvn verify` construye el front y `ng test` (Vitest) pasa; la jar sirve `/` y reenvía rutas del SPA;
   login desde el navegador contra el backend real.
5. Idempotencia y estado: los tokens no dependen de memoria del proceso (el servicio puede reiniciar sin perder sesiones).
6. TDD (RED→GREEN→REFACTOR) en el código de producción nuevo del backend.

## 7. Fases
1. `jwt-spring-boot-starter` + tests.
2. Archetype `jwt-auth`: dominio, casos de uso, persistencia, controller, migración.
3. Archetype `spa`: front, perfil Maven, controller de reenvío.
4. Integración: catalog, `render.yaml`, `Dockerfile`, README, agente `platform-architect`, prueba end-to-end generando un proyecto.
