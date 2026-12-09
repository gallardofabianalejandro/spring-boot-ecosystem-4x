# SDD-011 - Backend API v1 con front SPA separado (3 tier) y variante `spa-standalone` del ecosistema (2026-12-09)

Estado: APROBADO el 2026-12-09 por el usuario, junto con el SDD-012 (template `spa-standalone`, que se separa de este documento). Criterio rector del usuario: **modelo y estructura profesionales, completos y reutilizables (banco u otros clientes), sin simplificar para el lab**; si un starter ya resuelve algo se usa, y si le falta algo se mejora el starter (eso es un hallazgo del ecosistema), no se esquiva. Se descartan las recomendaciones de recorte de `simplicity-architect` que bajaban el piso (cliente completo, `If-Match` obligatorio, doble mecanismo de concurrencia, interceptores, validador de contrato). Continua SDD-004 (spa + jwt-auth), SDD-006, SDD-008, SDD-009 y SDD-010.

## 0. Aclaraciones (grilling)
| Ambiguedad detectada | Pregunta | Respuesta |
|---|---|---|
| Donde vive el trabajo | Carpeta nueva o evolucion del lab 1 | Evolucion del lab 1 (usuario) |
| Tecnologia de front | Angular, React, otro | SPA con Angular; ya existe la opcion `spa` (usuario) |
| Alcance sobre el ecosistema | Solo el lab o tambien el template | Ecosistema y template deben quedar armados, con pasos documentados (usuario) |
| "Front separado" | Mismo jar o despliegue propio | Build y despliegue propios (Static Site de Render), la API sin `frontend-maven-plugin` (usuario) |
| "Camino de Render" para la sesion | Rewrite same-origin o llamadas directas con CORS | **Abierta**: D1 (seccion 10), se cierra con un ADR |
| "Mejores practicas de API" | Cuales y hasta donde | Lista cerrada de la seccion 4.3; lo que no esta ahi queda fuera |
| "Que reemplaza a la vista Thymeleaf" | Conviven o se reemplazan | **Abierta**: D7 (recomendado: reemplazar; las 9 pruebas e2e actuales son la red de seguridad) |

Se averiguo en el codigo en vez de preguntar: firmas de los puertos de entrada y comportamiento de `CartUseCaseImpl` / `CheckoutUseCaseImpl` del lab (seccion 3.2).

## 1. Contexto y objetivo
El lab 1 (tienda eShop, `com.eshop.monolith`, Spring Boot 4.2, hexagonal, PostgreSQL + JPA + Flyway) hoy sirve vistas Thymeleaf + htmx desde el mismo proceso (`api/web`) con un usuario unico por `WEB_PASSWORD`. El presentador y la logica estan acoplados en un solo despliegue.

Objetivo: pasar a **3 tier / N capas** reales:
1. Backend **API-driven** (`api/rest`, hoy vacio) versionado en `/api/v1`, contract-first, sin conocer al front.
2. Front **SPA Angular** con build y despliegue propios, que consume solo la API.
3. Base PostgreSQL.

Segundo objetivo: que el ecosistema y el archetype puedan generar esa forma para futuros labs (hoy `spa` empaqueta el front dentro del jar, un solo despliegue), con los pasos documentados, y usar el lab para **descubrir huecos** del ecosistema (seccion 11).

Dolor concreto que se corrige en el camino: el carrito lee-modifica-guarda sin control de concurrencia (`CartUseCaseImpl`: `getCart(...)` y luego `carts.save(...)`); dos "agregar" simultaneos pierden una unidad.

## 2. Alcance y fuera de alcance
### A. Lab 1 evoluciona a API v1 + SPA separada (primero)
Dentro:
- Controllers en `api/rest` sobre los casos de uso existentes, request/response propios (no exponen `domain.model`), errores RFC 9457.
- Spec OpenAPI 3.1 escrita antes del codigo (contract-first), versionada en el repo.
- Autenticacion `jwt-auth` con usuarios en base (reemplaza `WEB_PASSWORD`).
- Bloqueo optimista del carrito (`version` + ETag/If-Match) y `Idempotency-Key` en el checkout.
- Paginacion en listados, dinero como decimal en string.
- Proyecto Angular en `frontend/` con cliente TypeScript generado de la spec.
- Retiro de `api/web` (Thymeleaf/htmx) una vez que la SPA pasa las 9 pruebas e2e equivalentes (D7).
- e2e Playwright contra front separado + API + Postgres.
Fuera: pasarela de pago real, roles/permisos finos, busqueda y filtros de catalogo, administracion de productos, recuperacion de clave, MFA, SSR, PWA, internacionalizacion, microservicios (el lab 1 sigue siendo un monolito modular; esto separa presentacion, no dominios).

### B. Cambios al ecosistema / template
Dentro: nueva opcion del archetype (propuesta `spa-standalone`, D3), reglas en `catalog.json`, generacion de `frontend/` independiente, `render.yaml` con Static Site, e2e contra el front, README con pasos, pruebas en `tools/smoke_archetype.py` y `capability_rules.py`, bump de version y CHANGELOG.
Fuera: React/Vue, Keycloak/OIDC con front separado (se anota como variante futura), Docker Compose con nginx de produccion para Kubernetes mas alla de un `Dockerfile` opcional, tocar la opcion `spa` actual salvo documentar la diferencia.

### C. `render.yaml` con Static Site + API + base
Dentro: un Blueprint con tres recursos (Static Site del front, Web Service de la API desde la imagen Docker Hub existente, base free) y las reglas de reescritura o CORS segun D1. Fuera: dominio propio, CDN propio, previews por PR.

### D. Documentacion y pasos
Dentro: nueva seccion en `docs/DESPLEGAR_EN_RENDER.md` (Static Site), guia "front separado paso a paso" en el README generado, ADR de la decision D1 (y ADR de herramienta de cliente D2 si se justifica), CHANGELOG. Fuera: videos, infografias.

## 3. Arquitectura 3-tier
### 3.1 Responsabilidades
| Capa | Tecnologia | Responsabilidad | NO hace |
|---|---|---|---|
| Presentacion | Angular (SPA estatica) | Pantallas, estado de UI, validacion de formularios para UX, mostrar errores de la API, guardar el access token en memoria | Reglas de negocio, calculo de totales como fuente de verdad, acceso a la base |
| API | Spring Boot 4.2, hexagonal (`api/rest` -> `application` -> `domain`) | Contrato HTTP, autenticacion y autorizacion, validacion de entrada, reglas de negocio, concurrencia e idempotencia, errores RFC 9457 | HTML, estado de sesion de servidor (stateless), conocer rutas del front |
| Datos | PostgreSQL + Flyway | Persistencia, restricciones (unicas, FK), version de fila | Logica de negocio |
Regla: la unica fuente de verdad del contrato es `openapi/openapi.yaml`. El front depende de la spec; la API la cumple. Nada mas los acopla.

### 3.2 Casos de uso existentes (verificado en el codigo del lab)
| Puerto | Firma | Observacion para la API |
|---|---|---|
| `ListProductsUseCase` | `List<Product> listProducts()` | Sin paginacion: pagina en memoria o puerto nuevo con `Paged<Product>` (`Paged` ya existe en `domain.model`). Ver 4.3 |
| `AddToCartUseCase` | `ShoppingCart addToCart(String userName, long productId)` | Suma de a uno. No sirve tal cual para `PUT` con cantidad absoluta |
| `ChangeItemQuantityUseCase` | `ShoppingCart changeQuantity(String userName, long productId, int quantity)` | Comportamiento si el producto no esta en el carrito: **NO VERIFICADO** (lo decide `ShoppingCart.changeQuantity`) |
| `RemoveFromCartUseCase` | `ShoppingCart removeFromCart(String userName, long productId)` | Directo a `DELETE` |
| `GetCartUseCase` | `ShoppingCart getCart(String userName)` | Devuelve carrito vacio si no existe |
| `CheckoutUseCase` | `Order checkout(String userName, ShippingAddress address)` | `@Transactional`; carrito inexistente -> `EmptyCartException`. Sin idempotencia |
| `ListOrdersUseCase` | `List<Order> listOrders(String userName)` | Sin paginacion |
Ids de producto son `long`. El usuario es el `userName` (String), que sale del token.

Cambios inevitables sobre lo "reutilizable sin cambio" (se declaran, no se esconden):
1. `ShoppingCart` gana `version` y los puertos de salida/entrada la reciben o la propagan (bloqueo optimista, 4.4). Las firmas actuales no cambian si la version viaja dentro del agregado y el adaptador JPA usa `@Version`; la comparacion con `If-Match` necesita un parametro `expectedVersion` (cambio de firma, o comando nuevo). Se decide en la slice 3.
2. `PUT /cart/items/{productId}` con cantidad absoluta (upsert) probablemente requiere un caso de uso nuevo `SetCartItemQuantityUseCase` (si `changeQuantity` falla con item ausente). Decision en slice 3 segun lo que haga `ShoppingCart`.
3. `GET /orders/{id}` (para que `Location` apunte a algo) requiere `GetOrderUseCase` nuevo (propiedad verificada por usuario).
4. Paginacion: variantes paginadas de `ListProducts` y `ListOrders` (o parametros nuevos) devolviendo `Paged<T>`.
Cada uno nace con test RED primero; ninguno toca `domain` con dependencias externas.

### 3.3 Diagrama
```
 Navegador
    |
    |  1) GET /  (estaticos: index.html, main.js, css)
    v
 +-------------------------------+            +-----------------------------------------+
 | Static Site (Render) / nginx  |            | Web Service API  (imagen Docker Hub)    |
 | Angular SPA (dist/browser)    |  /api/*    |  api/rest  ->  application  ->  domain  |
 |  - rutas, componentes, signals| ---------> |  jwt-auth (stateless)  CORS? (D1)       |
 |  - cliente TS generado        |  (rewrite  |  ProblemDetail, ETag/If-Match,          |
 |  - token de acceso en memoria |   o directo|  Idempotency-Key, /actuator/health      |
 +-------------------------------+   con CORS)+--------------------+--------------------+
                                                                    | JDBC / Flyway
                                                                    v
                                                      +-------------------------+
                                                      | PostgreSQL (Render free)|
                                                      | users, products, carts, |
                                                      | orders, idempotency_keys|
                                                      +-------------------------+
 Contrato:  openapi/openapi.yaml  --genera-->  cliente TS (front)   --verifica--> API (test de contrato)
```
Dependencias de paquetes en la API (sin cambios respecto de la hexagonal del proyecto): `api` y `infrastructure` -> `application` -> `domain`. Se agrega regla ArchUnit: clases de `api.rest` no dependen de `domain.model` (los DTO de respuesta son propios, mismo criterio que SDD-010 4.5).

## 4. Contrato de la API v1
### 4.1 Convenciones
- Base `/api/v1`. Excepcion: `/api/auth/*` queda fuera de `/api/v1` porque la cookie de refresh tiene `Path=/api/auth` (D5; hueco G1).
- JSON, UTF-8. Dinero como **decimal en string** (`"19.99"`) con `currency` aparte (`"USD"`), nunca `number`. Fechas ISO-8601 UTC.
- Usuario **siempre del token** (claim `sub`), nunca de la ruta ni del body: no existe `/users/{userName}/cart`; es `/cart`. Intentar usar un recurso de otro usuario devuelve 404 (no 403, para no revelar existencia).
- Errores: `application/problem+json` (RFC 9457) con `type`, `title`, `status`, `detail`, `instance` y extension `errors: [{field, code, message}]` para validacion por campo. Nunca se expone el mensaje de una excepcion inesperada (500 generico con `traceId`). El starter `errors` ya devuelve 422 para validacion (SDD-004 s9); se mantiene 422 y no 400 para validacion de campos.
- Paginacion: `?page=0&size=20` (page desde 0, size maximo 100). Respuesta `{content, page, size, totalElements}` (misma forma que `Paged`/`page-response` del starter core). Orden fijo por id; sin sort configurable (fuera de alcance).

### 4.2 Endpoints
| Verbo | Ruta | Request | Respuesta OK | Errores | Idempotencia / concurrencia |
|---|---|---|---|---|---|
| POST | `/api/auth/register` | `{username, password}` | 201 `{username}` | 409 usuario existe, 422 campos, 403 registro cerrado | Usuario unico por username (constraint) |
| POST | `/api/auth/login` | `{username, password}` | 200 `{accessToken, expiresIn}` + cookie refresh | 401 credenciales | - |
| POST | `/api/auth/refresh` | cookie | 200 `{accessToken, expiresIn}` | 401 | - |
| POST | `/api/auth/logout` | cookie | 204, borra cookie | - | Idempotente. **Existencia en el starter: NO VERIFICADO** (G2) |
| GET | `/api/auth/me` | token | 200 `{username}` | 401 | Seguro |
| GET | `/api/v1/products?page&size` | - | 200 pagina de `{id, name, description, price, currency}` | 401 | Seguro, cacheable |
| GET | `/api/v1/cart` | token | 200 `{items:[{productId, name, unitPrice, quantity, subtotal}], total, currency, version}` + `ETag: "<version>"` | 401 | Carrito vacio si no existe (version 0) |
| PUT | `/api/v1/cart/items/{productId}` | `{quantity}` (1..99) + `If-Match` | 200 carrito completo + `ETag` nuevo | 401, 404 producto, 412 `If-Match` desactualizado, 422 cantidad invalida, 428 falta `If-Match`, 409 carrera detectada por `@Version` | PUT = cantidad absoluta, repetir da el mismo estado (idempotente) |
| DELETE | `/api/v1/cart/items/{productId}` | `If-Match` | 200 carrito completo + `ETag` nuevo | 401, 404 item no esta, 412, 428 | Quitar algo ya quitado: 404 (decision: el cliente refresca; D4 menciona alternativa 200) |
| POST | `/api/v1/orders` | `{shippingAddress:{...}}` + `Idempotency-Key` (UUID) | **201** + `Location: /api/v1/orders/{id}` + `{id, items, total, currency, status, createdAt, shippingAddress}` | 401, 422 carrito vacio (`EMPTY_CART`) o direccion invalida, 400/422 falta o mala `Idempotency-Key`, 409 mismo key en vuelo, 422 mismo key con payload distinto | Misma key + mismo payload: **200/201 con la misma orden** (replay), sin crear otra |
| GET | `/api/v1/orders?page&size` | - | 200 pagina de resumenes `{id, total, currency, createdAt, status}` (mas recientes primero) | 401 | Seguro |
| GET | `/api/v1/orders/{id}` | - | 200 detalle | 401, 404 (no existe o es de otro usuario) | Seguro |
Notas de contrato:
- El checkout se llama sobre `/orders` (recurso creado), no `/cart/checkout`.
- El `Idempotency-Key` y `If-Match` van documentados como `parameters` de header en la spec. `ETag`, `Location` y `Retry-After` (si aplica) como headers de respuesta.
- Direccion de envio: campos exactos los toma de `ShippingAddress` del dominio al escribir la spec (slice 1); no se inventan aqui.
- Codigos de dominio (`type` del Problem Details) estables: `EMPTY_CART`, `PRODUCT_NOT_FOUND`, `CART_VERSION_MISMATCH`, `IDEMPOTENCY_KEY_CONFLICT`, `IDEMPOTENCY_KEY_REUSED`, `VALIDATION_FAILED`.

### 4.3 Buenas practicas incorporadas y como se verifican
| Practica | Requisito | Verificacion |
|---|---|---|
| Contract-first OpenAPI 3.1 | `openapi/openapi.yaml` se escribe y revisa antes del controller; controllers a mano contra esa spec (opcion A de D2b, la mas simple) | Test de deriva: la spec que genera springdoc en un `@SpringBootTest` o `@WebMvcTest` coincide con la versionada (se normaliza orden). Falla si una cambia sin la otra |
| Cliente TS generado | El front no escribe tipos ni URLs a mano | `npm run api:generate` y `git diff --exit-code` en CI: si la spec cambio y el cliente no, falla |
| Recursos y verbos | Tabla 4.2 | Revision de la spec |
| Usuario del token | Ningun endpoint recibe usuario por ruta o body | Test: usuario A no ve el carrito ni la orden de B (404) |
| RFC 9457 con errores por campo | Un solo cuerpo de error | Test por cada codigo de la tabla |
| `Idempotency-Key` en checkout | Ver 4.5 | Tests de replay, en vuelo, payload distinto, reinicio |
| Bloqueo optimista | Ver 4.4 | Test de concurrencia (RED primero) |
| Paginacion | `page`, `size` con tope | Test de limites |
| Dinero string decimal | Sin `number` en la spec para importes | Lint de la spec (regla propia o revision) |
| Tests de contrato | Respuestas reales validadas contra la spec | Validador de respuestas en los tests de API; herramienta **NO VERIFICADA** para Boot 4 / OpenAPI 3.1 (spike, slice 0) |
| Seguridad | `jwt-auth` con usuarios en base; CORS solo si D1 = camino 2; CSRF segun camino | Seccion 5 |

### 4.4 Concurrencia del carrito (defecto conocido)
- La fila del carrito lleva `version` (`@Version` en la entidad JPA, en `infrastructure/persistence`; el dominio solo expone un entero).
- Dos niveles:
  1. **Servidor**: `@Version` detecta la carrera dentro de la transaccion (lectura y guardado) y lanza una excepcion de dominio mapeada a 409 `CART_VERSION_MISMATCH` (fix del defecto aunque el cliente no mande nada).
  2. **Cliente**: `If-Match: "<version>"` obligatorio en mutaciones; si no coincide con la version actual, 412; si falta, 428. Evita "ultimo gana" entre pestanas.
- Test RED inicial: dos `addToCart`/`PUT` simultaneos sobre el mismo carrito (Testcontainers + hilos con latch, sin `Thread.sleep`): exactamente uno termina OK y el otro recibe 409/412; nunca se pierde una unidad en silencio.
- D4 deja abierto si `If-Match` es obligatorio (recomendado) u opcional.

### 4.5 Idempotencia del checkout
- Clave: header `Idempotency-Key` (UUID generado por el front al abrir la pantalla de checkout y reutilizado en reintentos). La clave interna es **(usuario, operacion `checkout`, key)**; el hash del payload se guarda para detectar reuso con otro cuerpo.
- Duplicado en vuelo: 409 `IDEMPOTENCY_KEY_CONFLICT` con `Retry-After`. Mismo key y mismo payload ya completado: devuelve la orden original. Mismo key con payload distinto: 422 `IDEMPOTENCY_KEY_REUSED`.
- Retencion de la clave: mayor que cualquier ventana de reintento del cliente (minimo 24 h; valor final en la implementacion).
- **Atomicidad**: la orden, el borrado del carrito y el registro de la clave deben confirmarse en la **misma transaccion**; si no, un corte entre "orden creada" y "clave guardada" permite duplicar al reintentar. Dos opciones, decision en slice 4:
  - (a) `IdempotencyStore` JDBC del starter `persistence` (tabla `idempotency_keys`, opt-in). Que su API permita registrar en la misma transaccion que la orden: **NO VERIFICADO** (hueco G5).
  - (b) Columna `idempotency_key` con restriccion unica `(user_name, idempotency_key)` en `orders`: atomico por construccion, sin tabla extra. Recomendada si (a) no se verifica.

## 5. Seguridad y sesion
### 5.1 Modelo
- `jwt-auth` (SDD-004): access token corto en `Authorization: Bearer`, refresh en cookie `HttpOnly; SameSite=Strict; Path=/api/auth`, usuarios en tabla con BCrypt, `JWT_SECRET` obligatorio fuera de `local`. Reemplaza `WEB_PASSWORD` y el form login: la migracion Flyway de `app_user` se suma a las del lab. El registro queda abierto solo para pruebas (`APP_AUTH_REGISTRATION_ENABLED`).
- Access token **solo en memoria** del front (signal en `AuthService`); al cargar la app se recupera la sesion con `POST /api/auth/refresh` (patron ya probado en SDD-004 s9).
- La API es stateless: sin sesion de servidor, sin CSRF en `/api/v1/**` (no hay cookie de sesion que abusar). `/api/auth/refresh` es el unico endpoint que lee cookie y mantiene su proteccion (SDD-004 s5.2).
- `userName` = `sub` del token. Una sola fuente en el controller (resolver de argumento), cero logica de negocio ahi.

### 5.2 El problema de la cookie en Render
La cookie de refresh es `SameSite=Strict` y `Path=/api/auth`: solo viaja same-origin. En Render, Static Site y Web Service viven en `*.onrender.com` como **origenes distintos**, y `onrender.com` esta en la Public Suffix List, asi que el navegador los trata como sitios distintos (cross-site): la cookie no viaja. Hay que elegir.

### 5.3 Decision abierta D1: como se comunica el front con la API
| Criterio | Camino 1: rewrite `/api/*` en el Static Site hacia la URL **publica** de la API | Camino 2: llamadas directas front -> API con CORS |
|---|---|---|
| Origen para el navegador | Uno solo (same-origin) | Dos (cross-origin, cross-site) |
| CORS | No hace falta | Obligatorio (origen, metodos, headers `Authorization`, `If-Match`, `Idempotency-Key`, `ETag` expuesto, `credentials`) |
| Cookie refresh actual | Funciona sin tocar (`SameSite=Strict`) | No viaja: requiere `SameSite=None; Secure` (+ CORS con credenciales) o sacar el refresh de cookie (token en otro lado, mas riesgo XSS) |
| Cambios en la API | Ninguno | CORS en `security`, cookie configurable (hueco G3) |
| Latencia | Un salto extra por el proxy de Render. Un reporte comunitario aislado midio ~400 ms contra ~40 ms directo: **anecdotico, NO VERIFICADO** | Directa |
| Costo | Ese trafico cuenta como ancho de banda del Static Site: **NO VERIFICADO** el impacto real en el plan free | No cuenta |
| Configuracion | `routes` de tipo `rewrite` en `render.yaml`; las reglas de redirect/rewrite de `/api/*` deben ir **arriba** del fallback del SPA (`/* -> /index.html`); Render **no aplica** las reglas si existe un recurso estatico en esa ruta | `VITE_API_URL`-like (en Angular: `environment`/config en tiempo de build o de arranque) |
| URL interna del servicio como destino | Las fuentes consultadas indican que falla con 502; usar la URL publica | No aplica |
| Dormido del plan free | El primer `/api/*` espera el arranque de la API; comportamiento del proxy ante timeout largo: **NO VERIFICADO** | El front maneja el timeout directamente |
| Es lo que recomienda Render | No (el tutorial de Render usa el camino 2) | Si |
| Portabilidad a Kubernetes/nginx | Alta: mismo patron (ingress/nginx `/api` -> servicio) | Requiere CORS igual |
| Con dominio propio | Se vuelve innecesario si front y API comparten dominio (ej. `app.x.com` y `api.x.com` same-site) | Idem |
Recomendacion inicial: **camino 1 para el lab** (conserva el contrato de cookie ya probado, sin CORS, igual a como se corre en local con el proxy de `ng serve` y en Kubernetes con nginx), y **reevaluar con dominio propio**. Lo cierra un ADR redactado por `adr-engineer` luego de la slice 0 (medir latencia y comportamiento con la API dormida en Render, que hoy esta NO VERIFICADO). Si el spike muestra 502/timeouts con la API dormida o ancho de banda inaceptable, se pasa al camino 2 y se abre el trabajo G3 (cookie `SameSite=None; Secure` + CORS en `security`).
Resiliencia independiente de D1: en cualquier camino la SPA tolera que la API tarde en despertar (seccion 6.5).

## 6. Front: Angular
Criterio de simplicidad: lo minimo para que un arquitecto Java lo mantenga sin ser experto de front. Una sola forma de hacer cada cosa; sin NgRx ni librerias de estado; sin modulos NgModule.

### 6.1 Estructura recomendada (feature folders)
```
frontend/
  openapi -> ../openapi/openapi.yaml     (la spec vive en el backend; el front la lee)
  src/app/
    core/
      api/            cliente generado (NO se edita a mano) + api.config.ts (base URL)
      auth/           auth.service.ts (signal del token, login, refresh, logout), auth.guard.ts
      http/           auth.interceptor.ts, refresh.interceptor.ts, error.interceptor.ts, etag.interceptor.ts
      errors/         problem-details.ts (tipo + parser), error-message.service.ts
    features/
      catalog/        catalog.page.ts, product-card.component.ts, catalog.store.ts (signals)
      cart/           cart.page.ts, cart.store.ts, cart-item.component.ts
      checkout/       checkout.page.ts, checkout.store.ts (genera la Idempotency-Key)
      orders/         orders.page.ts, order-detail.page.ts
      auth/           login.page.ts, register.page.ts
    shared/           ui sin logica de negocio (boton, spinner, banner de error, aviso "despertando servidor")
    app.routes.ts, app.config.ts
```
### 6.2 Reglas
- Componentes **standalone**, `ChangeDetectionStrategy.OnPush`, **signals** para estado (`signal`, `computed`); un `*.store.ts` por feature con las llamadas al cliente generado. Los componentes solo leen signals y llaman metodos del store.
- **Servicios de dominio separados del HTTP**: el store conoce el caso de uso ("agregar al carrito") y delega el transporte al cliente generado; ningun componente usa `HttpClient` directamente.
- Interceptores: `auth` (adjunta Bearer solo a la URL de la API), `refresh` (ante 401 reintenta una vez tras `/auth/refresh`, cola de espera para pedidos concurrentes), `etag` (guarda el ETag del carrito y lo manda en `If-Match`), `error` (convierte la respuesta en `ProblemDetails` tipado).
- Errores: parser unico de `application/problem+json`; `errors[]` se mapea a los controles del formulario por `field`; 412/409 del carrito disparan "recargar carrito" automatico y aviso; 422 de checkout muestra el motivo de dominio.
- Rutas: `/` catalogo, `/cart`, `/checkout`, `/orders`, `/orders/:id`, `/login`, `/register`; `authGuard` en las privadas; `returnUrl` solo interno (leccion de SDD-004 s9). Fallback del servidor a `index.html` (en Static Site, regla de reescritura del SPA).
- Dinero: se trata como string; el formateo para mostrar es del front, el calculo es del servidor (no se suma en cliente).
- Config de la URL de la API: `/api` relativo en camino 1; si D1 = camino 2, un `config.json` cargado en el arranque (evita recompilar por ambiente).
- El cliente generado no se edita; se regenera con `npm run api:generate` y se versiona (D2).

### 6.3 Herramienta del cliente generado (decision abierta D2)
Candidatas conocidas: `openapi-typescript` (solo tipos, ligero, tipos de `paths`), `@hey-api/openapi-ts`, `orval`, `ng-openapi-gen` y `openapi-generator` (generador `typescript-angular`). **No pude consultar la documentacion actual en esta sesion (no hay acceso a Context7), por eso no fijo una como definitiva ni afirmo versiones, soporte de OpenAPI 3.1 ni compatibilidad con Angular 22: NO VERIFICADO.** Criterios de eleccion: soporta OpenAPI 3.1, genera clases/funciones Angular con `HttpClient` y signals-friendly, salida determinista (sirve `git diff --exit-code`), mantenimiento activo, sin runtime pesado, que respete cabeceras personalizadas (`If-Match`, `Idempotency-Key`) y lea el `ETag` de la respuesta. Recomendacion provisoria por simplicidad: generar **solo tipos** del contrato (tipo `openapi-typescript`) y servicios finos escritos a mano sobre `HttpClient`, y pasar a un generador de clientes completo solo si el volumen de endpoints lo justifica. La slice 0 verifica con Context7 la herramienta y fija una (con ADR si hace falta).

### 6.4 Pruebas del front
Vitest (como SDD-004): servicios/stores con `HttpTestingController`, interceptores, parser de Problem Details, guard, componentes de las paginas. Se escriben junto al codigo (TDD donde sea logica: refresh, etag, parser, store del carrito).

### 6.5 Plan free de Render y arranque en frio
La API se duerme a los 15 min sin trafico. Medicion local con los limites del plan (docs/DESPLEGAR_EN_RENDER.md s4): arranque 150-200 s con 0,1 CPU; Render indica hasta ~1 min para despertar (en Render real: **NO VERIFICADO**, las dos cifras no coinciden). La SPA (estatica) siempre responde. Requisito: el front debe mostrar estado "el servidor esta despertando" (timeout largo, reintentos con espera sobre `GET /actuator/health` o el primer pedido) en vez de un error. Los e2e contra Render esperan la salud de la API con un tope largo antes de empezar.

## 7. Cambios al archetype y al catalogo
### 7.1 Relacion con `spa` actual
| | `spa` (SDD-004) | `spa-standalone` (nuevo, propuesta) |
|---|---|---|
| Despliegue | Un solo jar: front empaquetado en `static/` | Dos: API (imagen) y front (Static Site / nginx) |
| Build del front | `frontend-maven-plugin` dentro de `mvn verify` | Fuera de Maven: `npm ci && npm run build` propio; `mvn verify` no descarga Node |
| `AngularForwardController` | Si | No (el fallback lo hace el hosting estatico) |
| Cookie refresh | Same-origin siempre | Segun D1 |
| `render.yaml` | Un web service | API + Static Site (+ base) |
| e2e | Contra el jar | Contra front + API (dos URL o una con rewrite) |
| Lista de rutas del SPA | Duplicada en front y controller (SDD-008 hallazgo) | Solo en el front |
Se conserva `spa` tal cual: es mas simple cuando un solo despliegue alcanza.

### 7.2 Nombre y modelado (decision abierta D3)
Propuesta: **opcion nueva `spa-standalone`** en `archetypeOptions` (visible y explicable en el selector, con `explain`, igual que los modos de `web-ui` en SDD-006). Alternativa: propiedad `frontMode=embedded|separate` sobre `spa` (menos opciones, pero oculta la diferencia y complica `requires`). Recomendada: opcion nueva, porque el catalogo y `capability_rules.py` ya resuelven `requires`/`conflictsWith` y el selector las explica sin codigo nuevo.

### 7.3 Reglas de compatibilidad (propuestas)
| Regla | Valor |
|---|---|
| `requires` | `jwt-auth \| oidc-auth` (como `spa`); `oidc-auth` queda marcado "no verificado" para front separado (la redireccion y el `issuer` interactuan con D1) |
| `conflictsWith` | `spa` (dos formas de front), `web-ui` (cadena de seguridad web) |
| Con `web-ui-hybrid` | Excluido (mismo motivo que `spa`) |
| Con `persistence` | Recomendado; lo exige `jwt-auth` |
| Con `includeSample` (SDD-009) | Compatible; la pantalla de ejemplo del front sigue la convencion de marcadores `sample:begin/end` |
| Con `new-entity-tool` / SDD-010 | `--ui=angular` pasa a funcionar tambien con `spa-standalone` (el destino es `frontend/`) |

### 7.4 Que genera `spa-standalone`
- `frontend/` independiente: Angular + Tailwind (misma base que `spa`), `package.json` propio, `npm run api:generate`, Vitest, proxy de `ng serve` a `localhost:8080` (camino 1, mismo origen en desarrollo).
- Sin `frontend-maven-plugin`, sin `AngularForwardController`, sin `static/` generado; el `pom` de la API no sabe del front.
- `openapi/openapi.yaml` inicial + test de deriva de spec.
- `frontend/Dockerfile` + `nginx.conf` **opcionales** para Kubernetes/otros hostings (reverse proxy `/api` -> API, fallback SPA).
- `render.yaml`: Web Service de la API (como hoy) + Static Site del front (`rootDir: frontend`, comando de build, directorio publicado de `dist`, `routes` con rewrite `/api/*` hacia la URL publica de la API y fallback SPA ultimo) + base free. Nombres exactos de claves del Blueprint para Static Site: **NO VERIFICADO**, se confirman con la documentacion de Render en la slice 7.
- `e2e/` ajustado: ambientes con dos URL (front y API) o una (rewrite), espera de salud de la API, mismos casos base de SDD-008 adaptados al dominio del servicio generado.
- README con pasos (3 terminos: correr local, desplegar API, desplegar front).
- Reglas ArchUnit nuevas del lado API: `api.rest` no depende de `domain.model`.

### 7.5 Pruebas del archetype
`tools/capability_rules.py` (reglas `requires`/`conflictsWith`), `tools/smoke_archetype.py` (generar con `spa-standalone`; `mvn verify` sin Node; `npm ci && npm test && npm run build` en `frontend/`; ausencia de `frontend-maven-plugin` y de `AngularForwardController`; `render.yaml` con las dos piezas; combinaciones invalidas abortan). Todo cambio al archetype exige prueba en el smoke.

## 8. Estrategia de pruebas (TDD RED -> GREEN -> REFACTOR)
| Nivel | Que | Herramienta | Punto de prueba (seam) |
|---|---|---|---|
| Dominio / casos de uso | Reglas de carrito y checkout ya cubiertas; nuevos: version, set de cantidad, get order, paginados | JUnit 5 + Mockito, sin Spring | Un test por regla en `application`/`domain` |
| API (`api/rest`) | Cada fila de 4.2: codigos, headers (`ETag`, `Location`, `If-Match`), usuario del token, errores Problem Details con `errors[]` | `@WebMvcTest` o `RestTestClient` (el que use el lab hoy; **NO VERIFICADO** cual es), sin `@SpringBootTest` para controllers | El controller con casos de uso mockeados |
| Contrato | Respuesta real valida contra la spec; spec generada == spec versionada | Validador contra OpenAPI (spike slice 0) + test de deriva | Un test de deriva y validacion en cada test de API |
| Persistencia | `@Version`, unica `(user, key)`, Flyway | Testcontainers Postgres | Adaptador JPA |
| Concurrencia | Dos mutaciones simultaneas del mismo carrito: una gana, la otra 409/412 | Testcontainers + latch (sin `Thread.sleep`, Awaitility si hace falta) | Caso de uso sobre Postgres real |
| Idempotencia / reinicio | Mismo key: una orden; reinicio entre pasos del checkout no duplica; test de reinicio ya existente del lab se conserva | Testcontainers; el existente | Caso de uso + store |
| Arquitectura | ArchUnit/Taikai existentes + `api.rest` sin `domain.model` + JaCoCo por capa (domain 90, application 80, infra 60, api 70) | Sin cambios de umbral | `ArchitectureTest` |
| Front | Stores, interceptores, parser de errores, guard, paginas | Vitest | Cada store/interceptor |
| e2e | Las 9 pruebas Playwright actuales como paridad funcional, adaptadas al SPA, mas casos nuevos de concurrencia (dos pestanas) y checkout con reintento | Playwright contra front separado + API + Postgres (Docker Compose local), y contra Render opcional | Navegador real |
Cobertura de criterios: cada criterio de la seccion 12 se prueba lo mas alto posible, una sola vez (e2e para flujos de usuario; contrato para forma HTTP; unit para reglas).

## 9. Plan por fases y slices
Fase LAB primero; la fase TEMPLATE empieza solo cuando el lab corre completo (slices 0 a 7 en verde, incluido Render). Cada slice es entregable y se ordena por riesgo. Cada una sigue TDD: primero el test RED, luego el minimo GREEN, luego refactor. Si una slice supera ~5 archivos de produccion se parte.

| # | Slice | Criterio de aceptacion verificable | Orden TDD | Verificacion | Checkpoint humano |
|---|---|---|---|---|---|
| 0 | Spike de riesgos (timebox 1 dia) | (a) Herramienta de cliente TS fijada tras consultar documentacion actual; (b) validador de contrato elegido; (c) se midio en Render real: rewrite hacia URL publica, latencia, comportamiento con la API dormida; (d) forma de Blueprint de Static Site confirmada | n/a (investigacion) | Notas en el ADR/SDD (D1, D2) | Si: D1 y D2 |
| 1 | Contrato `openapi/openapi.yaml` v1 + test de deriva + catalogo de errores | Spec valida OpenAPI 3.1; test de deriva en RED hasta que existan controllers | RED: test de deriva falla | `mvn test -Dtest=OpenApiContractTest` | Si: revisar la spec |
| 2 | Auth con usuarios en base (`jwt-auth`) + `GET /products` paginado + usuario del token | Login/registro/refresh; `/products` 401 sin token y 200 paginado con token; `WEB_PASSWORD` eliminado | RED: tests de API y de seguridad | `mvn verify` | No |
| 3 | Carrito: `GET`/`PUT`/`DELETE` con version, ETag e `If-Match` (corrige el defecto) | Test de concurrencia deterministico: una gana, la otra 409/412, ninguna unidad perdida; 412/428/422/404 segun 4.2 | RED: concurrencia primero | `mvn verify` | Si: decidir `SetCartItemQuantity` |
| 4 | Ordenes: `POST /orders` (201 + `Location`), `GET /orders`, `GET /orders/{id}`, `Idempotency-Key` | Replay, en vuelo, payload distinto, reinicio mid-checkout sin duplicar | RED: idempotencia y reinicio | `mvn verify` | Si: decidir 4.5 (a)/(b) |
| 5 | Front Angular: base, auth, catalogo, carrito, checkout, ordenes + cliente generado | Vitest en verde; `npm run build`; `api:generate` sin diff; la SPA completa la compra contra la API local | RED: Vitest de stores e interceptores | `npm test && npm run build` en `frontend/` | Si: revisar con el usuario las pantallas |
| 6 | e2e contra front separado + API + Postgres; retirar `api/web` | Las 9 pruebas de paridad en verde; casos nuevos (dos pestanas, reintento de checkout); Thymeleaf y `WEB_PASSWORD` fuera | RED: e2e adaptados fallan sin SPA | `task e2e` (local) | Si: aprobar el retiro de Thymeleaf (D7) |
| 7 | `render.yaml` con Static Site + API + base; despliegue | Blueprint aplica; SPA carga; login y compra funcionan en Render; e2e `E2E_ENV=render` en verde tras despertar la API; ADR de D1 redactado | n/a (despliegue) | Corrida manual + e2e | Si |
| -- | **Gate: el lab funciona de punta a punta** | Slices 0-7 cerradas | -- | -- | Si: aprobar pasar a TEMPLATE |
| 8 a 10 | Template (`spa-standalone`, catalogo, archetype, documentacion) | Ver **SDD-012** | -- | -- | -- |
| 11 | Documentacion del lab: diagramas draw.io como historial, infografias (por que se evoluciona, problemas, decisiones) y README | Diagramas versionados y PDFs generados | -- | Revision | Si |

## 10. Riesgos y decisiones abiertas
### Decisiones abiertas (cada una con recomendacion; no se asumen cerradas)
| # | Decision | Recomendacion | Se cierra |
|---|---|---|---|
| D1 | Cookie/CORS: rewrite same-origin (camino 1) o directo con CORS (camino 2) | Camino 1 para el lab, reevaluar con dominio propio | ADR tras slice 0 |
| D2 | Herramienta de cliente TS y modo (solo tipos vs cliente completo); D2b: contract-first manual (spec a mano + test de deriva) o generar interfaces Spring desde la spec | Solo tipos + servicios finos; spec a mano + test de deriva | Slice 0 |
| D3 | Modelado en el archetype: opcion `spa-standalone` o `frontMode` | Opcion nueva `spa-standalone` | Slice 8 |
| D4 | `If-Match` obligatorio (428 si falta) u opcional; `DELETE` de item ausente: 404 u 200 idempotente | Obligatorio; 404 | Slice 3 |
| D5 | `/api/auth/*` fuera de `/api/v1` (por el `Path` de la cookie) o mover todo a `/api/v1/auth` y ajustar el starter | Dejar fuera y registrarlo como gap | Slice 2 |
| D6 | Usuarios del lab: registro abierto en Render para pruebas vs usuario sembrado por migracion | Registro abierto solo para pruebas, como hoy | Slice 2 |
| D7 | Conviven Thymeleaf y SPA o se reemplaza | Reemplazar (`web-ui` y `jwt-auth` conflictan salvo el hibrido, y el hibrido excluye `spa`); las 9 pruebas e2e son la red | Slice 6 |
| D8 | Idempotencia del checkout: `IdempotencyStore` del starter o columna unica en `orders` | Columna unica si el store no admite la misma transaccion | Slice 4 |


### Decisiones cerradas (usuario, 2026-12-09)
| # | Decision tomada |
|---|---|
| D1 | Camino 1 (rewrite same-origin) para el lab; se mide en Render y, si falla con la API dormida, se pasa al camino 2 (G3). ADR-009 |
| D2 | Contract-first con spec escrita a mano + test de deriva + **validador de contrato de respuestas**, y **cliente TypeScript generado completo** (herramienta fijada en slice 0 contra documentacion actual); 4 interceptores como en 6.2 |
| D3 | Opcion nueva `spa-standalone` (SDD-012) |
| D4 | `If-Match` **obligatorio** (428), `@Version` en servidor (409) y 412; `DELETE` de item ausente: 404 |
| D5 | `/api/auth/*` fuera de `/api/v1` (por el Path de la cookie), registrado como G1 |
| D6 | Registro abierto con flag `APP_AUTH_REGISTRATION_ENABLED`, sin usuario sembrado |
| D7 | Se reemplaza Thymeleaf por la SPA; `api/web` se retira en la slice que pasan los e2e |
| D8 | Idempotencia con `IdempotencyStore` del starter **si admite la misma transaccion**, con hash de payload y estado en vuelo; si no lo admite se **mejora el starter** (gap G5) en vez de usar otra tabla |
| D9 | La fase TEMPLATE (slices 8 a 10) pasa al SDD-012 |

### Riesgos
| Riesgo | Impacto | Mitigacion |
|---|---|---|
| Cookie `SameSite=Strict` no viaja entre origenes de Render | Sesion no se recupera tras recargar | D1; probar en slice 0, no al final |
| Latencia y ancho de banda del rewrite (cifras anecdoticas) | UX y cuota del Static Site | Medir en slice 0; fallback a camino 2 |
| Rewrite hacia API dormida (timeout/502) | Primer pedido falla | Estado "despertando" en el front, espera de salud en e2e; confirmar comportamiento real |
| Solo una base free activa en la cuenta | No se puede desplegar el lab 1 y otro servicio con base a la vez; la base free vence a los 30 dias | El lab ya usa `eshop-db`; no crear una segunda; documentar; Flyway reconstruye el esquema |
| Plan free: la API se duerme (15 min) y arranca en 150-200 s medidos localmente | Primer request y e2e contra Render lentos o con falsos fallos | Espera de salud con tope de ~4 min en e2e; reintentos solo en el arranque, nunca en pruebas funcionales |
| Reuso de casos de uso "sin cambio" resulta insuficiente (version, upsert, get order, paginacion) | Mas cambios de los previstos en `application`/`domain` | Declarados en 3.2; cada uno con RED primero |
| Herramienta de cliente o validador de contrato sin soporte de OpenAPI 3.1 / Boot 4 / Angular 22 | Retrabajo | Slice 0 antes de escribir front |
| Dos repos de versiones (spec, API, front) se desincronizan | Front roto en silencio | Test de deriva + `git diff --exit-code` en CI |
| Usuario con poca base de front mantiene el SPA | Complejidad no asumida | Reglas de 6.2, una forma de hacer cada cosa, sin librerias de estado |
| Los 9 e2e actuales asumen vistas server-side | Adaptacion mayor a la prevista | La paridad es por comportamiento (agregar, quitar, cantidad, comprar, listar pedidos, acceso), no por selector |

### Resiliencia ante reinicios y re-ejecuciones (pregunta 6, obligatoria)
- **Estado persistido**: carrito, ordenes, usuarios y claves de idempotencia viven en PostgreSQL; la API es stateless (JWT con `JWT_SECRET` fijo): un reinicio o rolling update no pierde sesiones ni carritos. El access token en memoria del front se recupera con el refresh (cookie).
- **Idempotencia**: mutaciones del carrito son `PUT` absolutos; el checkout lleva `Idempotency-Key`. Un reinicio de la API en medio de un checkout deja la transaccion sin confirmar (nada a medias) o confirmada con la clave (4.5); el reintento del cliente da la misma orden. Existe un test de reinicio en el lab que se conserva y se extiende a este caso.
- **Reanudacion**: no hay proceso largo; cada request es corto y atomico.
- **Graceful shutdown**: `SIGTERM` con shutdown ordenado ya presente (`core`); el health de readiness depende de la DB, liveness no.
- **Re-ejecucion**: `api:generate` es determinista; migraciones Flyway versionadas; el Blueprint se puede reaplicar.

## 11. Gaps del ecosistema que este lab debe descubrir (lista a validar)
Cada fila se marca "confirmado" o "descartado" al cerrar la slice indicada y los confirmados pasan a un SDD o ticket propio.
| # | Posible gap | Se valida en | Estado |
|---|---|---|---|
| G1 | `/api/auth/*` no esta bajo `/api/v1`; versionado de API sin convencion en el template | Slice 2 | NO VERIFICADO |
| G2 | `jwt-auth` tiene `logout`? (borrar cookie) | Slice 2 | NO VERIFICADO |
| G3 | Cookie de refresh configurable (`SameSite`, `Secure`, `Path`, dominio) y CORS aplicado a la cadena JWT; hoy `security` provee `cors` pero no esta probado con `jwt-auth` | Slice 0 / 2 | NO VERIFICADO |
| G4 | Sin soporte de ETag / `If-Match` / 412 / 428 en el template (ni helper ni mapeo de errores) | Slice 3 | NO VERIFICADO |
| G5 | `IdempotencyStore` JDBC: transaccionalidad con la operacion de negocio, hash de payload, estado "en vuelo", retencion, integracion HTTP con `Idempotency-Key` (filtro o aspecto) | Slice 4 | NO VERIFICADO |
| G6 | Bloqueo optimista (`@Version`) sin patron ni excepcion de dominio estandar en `persistence`/`errors` | Slice 3 | NO VERIFICADO |
| G7 | Starter `errors`: soporte de `errors[]` por campo en el Problem Details y de los codigos 409/412/422/428 | Slice 2-4 | NO VERIFICADO |
| G8 | Contract-first: el archetype no trae spec versionada, test de deriva ni cliente generado; `openapi` starter es code-first (springdoc) y soporte de OpenAPI 3.1 en la version usada | Slice 0-1 | NO VERIFICADO |
| G9 | Paginacion: `page-response` de `core` vs `Paged` del dominio del lab; una sola convencion | Slice 2 | NO VERIFICADO |
| G10 | Principal del token en controllers: sin resolver de argumento estandar del template | Slice 2 | NO VERIFICADO |
| G11 | `spa`: ruta de reenvio duplicada en front y controller (ya conocido, SDD-008); el modo standalone la elimina | Slice 9 | Conocido |
| G12 | e2e del archetype asume jar unico y Items; para front separado hace falta dos URL, espera de salud y casos del dominio | Slice 6-9 | Conocido en parte |
| G13 | `render.yaml` generado no sabe de Static Site; DESPLEGAR_EN_RENDER.md no cubre sitios estaticos | Slice 7 | Confirmado (por lectura) |
| G14 | CI del front (cache de Node, `npm ci`, `api:generate` sin diff) no existe para servicios sin `frontend-maven-plugin` | Slice 9 | NO VERIFICADO |
| G15 | ArchUnit: regla `api.rest` no depende de `domain.model` (SDD-010 la propone solo para `api.web`) | Slice 2 | NO VERIFICADO |
| G16 | Rate limiting / bloqueo de login (starter `resilience` existe, no esta cableado a `/auth/login`; limitacion conocida de SDD-004) | Slice 2 | Conocido |
| G17 | Variante `oidc-auth` + front separado (redirect y `issuer` con D1) | Fuera; anotarla | Conocido |
| G18 | Dos servicios con base en una cuenta con una base free: sin guia de compartir base o usar otra opcion | Slice 7 | Conocido |

## 12. Criterios de aceptacion globales
Gherkin resumido; cada uno apunta al seam de la seccion 8.
```gherkin
Escenario: Compra de punta a punta con front separado
  Dado un usuario registrado y el catalogo cargado
  Cuando agrega un producto, cambia la cantidad, hace checkout con direccion valida desde la SPA
  Entonces ve su orden en "Mis pedidos" y el carrito queda vacio                      [e2e]

Escenario: Concurrencia en el carrito (defecto corregido)
  Dado un carrito con version N
  Cuando dos mutaciones simultaneas usan la misma version
  Entonces exactamente una aplica, la otra recibe 409 o 412 y no se pierde ninguna unidad   [concurrencia + API]

Escenario: If-Match desactualizado o ausente
  Cuando se muta el carrito con version vieja / sin If-Match
  Entonces 412 / 428 con Problem Details                                              [API]

Escenario: Checkout idempotente
  Cuando se repite POST /orders con la misma Idempotency-Key y payload
  Entonces devuelve la misma orden y no crea otra
  Y con distinto payload devuelve 422; en vuelo devuelve 409                           [API + persistencia]

Escenario: Reinicio durante el checkout
  Cuando la API se reinicia entre la creacion de la orden y la respuesta
  Entonces el reintento con la misma clave devuelve la orden, sin duplicar             [integracion]

Escenario: Aislamiento por usuario
  Cuando el usuario A pide la orden o el carrito de B
  Entonces recibe 404 y el usuario nunca se toma de la ruta                            [API]

Escenario: Contrato
  Entonces la spec generada coincide con openapi/openapi.yaml, las respuestas reales la cumplen y el cliente TS no tiene diff   [contrato + CI]

Escenario: Errores
  Entonces todo error es application/problem+json, con errors[] por campo en validacion y sin mensajes de excepciones inesperadas   [API]

Escenario: Separacion real
  Entonces la API arranca y pasa mvn verify sin Node ni frontend, el front construye y pasa Vitest sin la API, y api/rest no depende de domain.model   [ArchUnit + build]

Escenario: Despliegue en Render
  Dado Static Site + API + base free
  Cuando se abre la URL publica con la API dormida
  Entonces la SPA muestra "despertando" y, al estar lista, login y compra funcionan   [manual + e2e render]

Escenario: Template
  Dado el archetype con spa-standalone
  Entonces genera frontend/, openapi/, render.yaml con Static Site y e2e; mvn verify sin Node; combinaciones invalidas abortan; el servicio sin la opcion no cambia   [smoke + capability_rules]
```
Criterios transversales: `mvn verify` en verde con `ArchitectureTest`/Taikai y JaCoCo por capa (domain 90, application 80, infra 60, api 70); TDD RED -> GREEN -> REFACTOR en codigo de produccion nuevo; todo lo marcado NO VERIFICADO tiene dueño y slice donde se resuelve; Estado del SDD pasa a READY cuando D1-D8 tengan respuesta o recomendacion aceptada.

## 13. Agentes a invocar
- `simplicity-architect` y `adr-engineer`: revision del SDD antes de aprobar (recorte de la API, solo tipos frente a cliente completo, ADR de D1 y D2).
- `java-testing-engineer` (RED) y `spring-boot-engineer` (GREEN): slices 2 a 4 del lab.
- `gcp-cloud-engineer`: no aplica (Render). `bigquery-*`: no aplica, sin impacto en BigQuery.
- `diagram-engineer`: diagrama de arquitectura 3-tier y de secuencia de refresh con rewrite (Archify primero), en `docs/diagrams/sdd-011-*`.
- `platform-architect` / flujo del archetype: slices 8 a 10.
