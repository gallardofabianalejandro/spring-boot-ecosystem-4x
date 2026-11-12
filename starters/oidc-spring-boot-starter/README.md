# oidc-spring-boot-starter

OpenID Connect estandar para servicios que **validan** tokens emitidos por un proveedor externo (hoy Keycloak de pruebas, en `docker-local/`).
No emite tokens ni guarda usuarios: eso lo hace el proveedor. Parte de SDD-004, seccion 12.

## Activacion

Un solo mecanismo de autenticacion por vez (`app.infra.security.mode`, starter `security`). Este starter no crea ningun bean salvo con `mode=oidc`.

```yaml
app:
  infra:
    security:
      mode: oidc
spring:
  security:
    oauth2:
      resourceserver:
        jwt:
          issuer-uri: http://localhost:8180/realms/ecosystem   # propiedad estandar de Spring Boot
```

Con `issuer-uri`, Spring valida firma, emisor y vencimiento; el JWK set se descarga de forma perezosa (la app arranca aunque el proveedor este caido).

## Properties (`app.infra.oidc`)

| Property | Default | Descripcion |
|----------|---------|-------------|
| `enabled` | `true` | Apaga el starter completo |
| `roles-claims` | `realm_access.roles` | Caminos (con puntos) de los claims que contienen roles. Default de Keycloak |
| `client-id` | — | Si se define, tambien se leen los roles de `resource_access.<client-id>.roles` |
| `principal-claim` | `preferred_username` | Claim con el nombre de usuario; si falta se usa el `sub` |
| `authority-prefix` | `ROLE_` | Prefijo de las authorities (`hasRole("ADMIN")` busca `ROLE_ADMIN`) |

## Beans

- `ClaimRolesConverter`: roles de uno o varios claims a `GrantedAuthority`. Tolera claims ausentes o con forma inesperada (devuelve vacio).
- `OidcJwtAuthenticationConverter`: arma el `JwtAuthenticationToken` con esos roles y el nombre de usuario. Se pasa a
  `http.oauth2ResourceServer(o -> o.jwt(j -> j.jwtAuthenticationConverter(converter)))`.

Ambos son `@ConditionalOnMissingBean`.

## No incluye

La cadena de seguridad (rutas publicas y protegidas son decision del servicio), la validacion de audiencia, el login de la pantalla ni el
proveedor. El archetype (`oidc-auth`) genera la cadena y la variante de `spa` con Authorization Code + PKCE.
