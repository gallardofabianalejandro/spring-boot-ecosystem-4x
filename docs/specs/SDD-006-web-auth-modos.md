# SDD-006 - Modos de autenticacion de la interfaz web (`web-ui`) y selector explicativo (2026-11-18)

Estado: IMPLEMENTADO (2026-11-18), etapas 1 a 3. Continua SDD-002 (web-ui) y SDD-004 (jwt-auth).

## 1. Objetivo
1. Poder generar una app con pantallas Thymeleaf y seguridad real, no solo el usuario fijo de hoy.
2. Que el selector explique, antes de generar, que implica cada modo (que se genera, que hay que configurar, cuando conviene).

## 2. Situacion actual
- `web-ui`: formulario de login con **un usuario en memoria** (`WEB_USERNAME` / `WEB_PASSWORD`) y HTTP Basic para `/api/**`.
- `web-ui` y `jwt-auth` son excluyentes (`conflictsWith`): las dos declaran un `SecurityFilterChain` que cubre toda la app. `spa` y `oidc-auth` tambien chocan con `web-ui`.
- `web-ui` ya se puede combinar con `persistence`, pero no la usa para autenticar.

## 3. Los tres modos
| Modo | Identificador | Que hace | Requiere |
|---|---|---|---|
| **A. Usuario fijo** | `web-ui` (sin cambios) | Un usuario en memoria, formulario y sesion. Basic para `/api/**`. | nada |
| **B. Usuarios en base** | `web-ui-users` | Login por formulario y sesion contra tabla de usuarios (BCrypt), registro, logout. `/api/**` sigue con Basic contra los mismos usuarios. | `web-ui`, `persistence` |
| **C. Pantallas + API JWT** | `web-ui-hybrid` | Dos cadenas por ruta: `/api/**` JWT stateless (como `jwt-auth`) y el resto formulario con sesion. Mismos usuarios en base para las dos. | `web-ui`, `persistence`, `security`, `jwt` |

Reglas: B y C son excluyentes entre si; ambas requieren `web-ui`; C reemplaza el Basic de `/api/**` por JWT. `jwt-auth`, `oidc-auth` y `spa` siguen siendo excluyentes con `web-ui` y con sus modos (el hibrido ya incluye el JWT propio). `spa` con el hibrido queda fuera de alcance.

## 4. Decisiones
- **Los modos son capacidades del catalogo** (no una propiedad nueva del archetype): reutilizan `requires`, `conflictsWith` y las pruebas de `capability_rules.py`. En la generacion se normalizan como hoy `rabbitmq -> jms`.
- **Una sola tabla de usuarios** compartida por B, C y `jwt-auth` (misma migracion Flyway y misma entidad): no se duplican nombres ni esquemas.
- **Contrasenas con BCrypt**; el registro queda abierto solo en el perfil `local` (igual que `jwt-auth`).
- **Hibrido:** dos `SecurityFilterChain` con `securityMatcher` y `@Order`; CSRF activo en la cadena web y apagado en `/api/**`; sesion solo en la web.
- **Selector:** al tildar `web-ui` se muestra un dialogo con los tres modos como opciones excluyentes. Cada modo trae su explicacion desde el catalogo (campo `explain`), no desde el codigo de la ventana.

## 5. Contenido del dialogo del selector (por modo)
Para cada modo, el texto muestra: **que se genera** (archivos, tablas), **que hay que configurar** (variables, perfil), **que ofrece la app** (pantallas y endpoints), **limitaciones**, y **cuando elegirlo**. Los modos que requieren otras capacidades las marcan solas (`persistence`, `security`, `jwt`) y el selector avisa cuales se agregaron. Textos exactos en el catalogo (se redactan en la implementacion y se revisan aca).

## 6. Fuera de alcance
Roles y permisos por pantalla, recuperacion de contrasena, bloqueo por intentos, 2FA, `spa` junto al hibrido, revocacion de tokens.

## 7. Plan por etapas
1. **Etapa 1 - Selector y catalogo:** modos y campo `explain` en `catalog.json`; dialogo con la explicacion; pruebas de `capability_rules.py` para las reglas nuevas. Sin cambios en el generador: se puede publicar sola.
2. **Etapa 2 - Modo B:** entidad y repositorio de usuarios, `UserDetailsService`, registro, plantillas, migracion. Pruebas primero.
3. **Etapa 3 - Modo C:** doble cadena de seguridad y JWT en `/api/**`. Pruebas primero.
Cada etapa termina con un servicio generado de punta a punta.

## 8. Criterios de aceptacion
| Criterio | Verificacion |
|---|---|
| Modo A genera lo mismo que hoy | comparar con servicio actual |
| Modo B: registro, login, logout y acceso a `/dashboard`; `/api/**` con Basic | servicio generado + app corriendo |
| Modo C: `/dashboard` por sesion y `/api/**` solo con Bearer; sin token da 401, sin sesion redirige a login | servicio generado + app corriendo |
| Combinaciones invalidas rechazadas por el selector y por el generador | pruebas + generacion |
| `mvn verify` en verde (incluida `ArchitectureTest`) en A, B y C | tres servicios generados |
| El dialogo muestra la explicacion de los tres modos | prueba manual en la ventana |

## 9. Riesgos
- Dos cadenas de seguridad en un mismo servicio es la parte delicada: un `securityMatcher` mal acotado deja rutas sin proteger. Se prueba con pedidos con y sin credencial en cada ruta.
- El dialogo y la generacion de los modos B y C no estan verificados todavia: este SDD es un diseno.

## 10. Resultado (2026-11-18)
- **Etapa 1:** modos en `catalog.json` (`authModes`), dialogo del selector con la explicacion de cada uno y aviso cuando no hay ninguna capacidad de seguridad. 26 pruebas de `capability_rules.py`.
- **Reglas:** `web-ui` y `jwt-auth` solo conviven con `web-ui-hybrid` (campo nuevo `conflictsUnless`); al destildar el hibrido se conserva `web-ui` y se quita `jwt-auth`.
- **Modo B (`web-ui-users`):** `UserRegistrationService`, `DatabaseUserDetailsService`, `WebRegisterController` y `register.html`; reutiliza la tabla `app_user`, el dominio y el BCrypt de `jwt-auth`. `PasswordEncoder` BCrypt (el delegating no entiende los hashes sin prefijo).
- **Modo C (`web-ui-hybrid`):** `JwtSecurityConfig` con `@Order(1)` y `securityMatcher("/api/**")`; `WebSecurityConfig` con `@Order(2)`, sin Basic y con CSRF activo.
- **Verificado con `mvn verify`:** modo A 65 pruebas, modo B 79, modo C 106, todas en verde (incluidas `ArchitectureTest` y los flujos contra Postgres real).
- **Verificado con la app corriendo (jar, perfil local, Postgres):** en B y C, registro, registro duplicado, login correcto e incorrecto, `/dashboard` con sesion y anonimo, `/api` con y sin credenciales; en C ademas Bearer 200, Basic 401 y sin sesion creada por la API; en B Basic con usuarios de la base.
- **Observacion:** en B, igual que en A, `/dashboard` anonimo devuelve 401 si el cliente no pide HTML (Basic gana la negociacion); un navegador recibe la redireccion a `/login`.
- **No verificado:** despliegue (Render/Kubernetes) de los modos B y C, y sesion compartida entre varias instancias.
