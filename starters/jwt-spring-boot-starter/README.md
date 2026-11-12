# jwt-spring-boot-starter

Autenticación JWT (HS256) sobre Nimbus de Spring Security: emite y valida access y refresh tokens y
trae un filtro servlet. Parte de SDD-004. **Fase 1**: infraestructura de tokens; los usuarios, el login
y el registro viven en el servicio (archetype, fase 2).

## Activación

Un solo mecanismo de autenticación activo por vez, elegido con `app.infra.security.mode`
(starter `security`): `api-key` (default) o `jwt`. Este starter no crea ningún bean salvo con `mode=jwt`.

```yaml
app:
  infra:
    security:
      mode: jwt
    jwt:
      secret: ${JWT_SECRET}   # obligatorio, minimo 32 bytes; sin valor por defecto
```

Sin `secret` (o con menos de 32 bytes) la aplicacion **no arranca**. Guardarlo en Secret Manager.

## Properties (`app.infra.jwt`)

| Property | Default | Descripcion |
|----------|---------|-------------|
| `enabled` | `true` | Apaga el starter completo |
| `secret` | — | Clave HS256, minimo 32 bytes. Obligatoria con `mode=jwt` |
| `issuer` | `ecosystem` | Emisor; un token de otro emisor se rechaza |
| `access-token-ttl` | `15m` | Vida del access token |
| `refresh-token-ttl` | `7d` | Vida del refresh token |
| `excluded-paths` | login, refresh, logout, register, swagger, `/v3/api-docs/**`, `/actuator/**` | Rutas sin token. Llevan `/` inicial. `/**` prefijo, `/*` un nivel, el resto exacto |

## Beans

- `JwtTokenService`: `issueAccessToken(subject, roles)`, `issueRefreshToken(subject)`, `parseAccess`, `parseRefresh`.
  Lanza `InvalidTokenException` si el token esta vencido, alterado, firmado con otra clave, de otro emisor o es
  del tipo equivocado (un refresh token nunca sirve como access token).
- `JwtAuthFilter`: valida `Authorization: Bearer`, deja la autenticacion en el `SecurityContext` con authorities
  `ROLE_<rol>` y responde 401 JSON si falta o es invalido.

Ambos son `@ConditionalOnMissingBean`: el servicio puede reemplazarlos.

## Sin estado en memoria

Los tokens se validan solo con el secreto: un reinicio o una segunda instancia no invalidan sesiones.
Emision determinista dado el mismo instante (sin `jti` aleatorio). No hay revocacion de refresh tokens (fuera de alcance, SDD-004).

## Pendiente

Endpoints de login/refresh/registro, usuarios y cookie `HttpOnly` del refresh token: fase 2 (archetype).
