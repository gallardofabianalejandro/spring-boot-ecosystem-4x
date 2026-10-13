# SDD-002 — Capacidades `web-ui` y `mail`, y soporte de Render con DB/Redis

Estado: IMPLEMENTADO (2026-10-12). Continúa SDD-001. Stack: Java 25 / Boot 4.1.x / Maven.

## 1. Objetivo
Poder generar aplicaciones con interfaz web para desplegarlas y probarlas (Render), sin sumar Node ni un
build de frontend. Angular/React (SPA) quedan fuera por ahora; se contempla una opción `spa` futura.

## 2. Alcance
- **Capacidad `web-ui`** (opción del archetype, va en el mismo `-Dcapabilities`):
  Thymeleaf + HTMX, páginas `index`/`login`/`dashboard` con Pico CSS vía webjar (sin CDN), controller en
  `api/web` que reutiliza los use cases (hexagonal intacta), login por formulario (usuario en memoria desde
  `app.web.*`), HTTP Basic para `/api/**` con CSRF ignorado solo ahí. Sin credencial por defecto en producción:
  `WEB_PASSWORD` es obligatoria (perfil `local`: admin/admin).
- **Capacidad `mail`**: `spring-boot-starter-mail` + properties `MAIL_HOST/MAIL_PORT` + Mailpit en `compose.yml`.
  Solo cableado de infraestructura, sin código de envío.
- **Render**: `render.yaml` suma base Postgres (`persistence`) y Key Value (`redis`) y las variables de
  conexión; `application.yml` acepta `DB_HOST/DB_PORT/DB_NAME` además de `DB_URL`.
- JWT para REST: no se construye; lo cubre la capacidad `security` existente.

## 3. Fuera de alcance
Angular/React, MySQL/MariaDB (Render solo ofrece Postgres), AWS/Floci, jOOQ, JdbcClient, Modulith, Gradle.

## 4. Criterios de aceptación
1. Sin `web-ui`/`mail` el servicio generado es idéntico al de SDD-001 (sin archivos web).
2. Con `web-ui`: `mvn verify` en verde, incluida `ArchitectureTest`; `/` público, `/dashboard` redirige a login,
   login válido accede, crear item vía HTMX devuelve el fragmento.
3. La imagen arranca en producción solo con `WEB_PASSWORD` definida.
4. `web-ui` junto a `security` documenta si hay conflicto de filtros de seguridad.
5. `render.yaml` válido sintácticamente (despliegue real en Render: no verificado).

## 5. Resultado
- Verificado: servicio por defecto sin cambios (13 tests); `web-ui` 18/18; `web-ui`+persistence+redis+mail 18/18
  (Postgres y Redis reales por Testcontainers); runtime del jar con `web-ui`: home pública, `/dashboard` redirige a
  login, login por formulario, API con Basic (401/201), fragmento HTMX, y la app NO arranca sin `WEB_PASSWORD`.
- Detalle de diseño: `WebSecurityConfig` queda excluida de la regla Taikai de excepciones genéricas porque
  `HttpSecurity.build()` declara `throws Exception`.
- No verificado: `web-ui` junto a `security` (api-key) más allá de que el contexto carga; `render.yaml` con
  `databases`/`keyvalue` solo validado como YAML; imagen Docker de `web-ui` (Docker Desktop dejó de responder
  durante la prueba, se verificó el jar directamente).
