# ADR-015: opcion jwt-resource del archetype (servicio que solo valida tokens)

Fecha: 2026-12-12. Estado: aceptado.

## Contexto
ADR-013 dejo abierta la pregunta de que pasa cuando aparece un segundo servicio con la misma seguridad. En el lab eShop, catalog-service y basket-service validan el access token HS256 que emite identity: tenian la misma configuracion escrita a mano (cadena de filtros sin sesion, decoder con secreto compartido y emisor esperado).

## Decision
Nueva opcion `jwt-resource` en el archetype: genera `JwtResourceSecurityConfig` (/api/** exige token; salud y documentacion abiertas; 401 sin token) y `JwtResourceProperties` (`app.resource.jwt.secret` de 32 bytes minimo y `issuer`), mas sus tests (firma ajena, emisor distinto, vencido, secreto corto).
- Es excluyente con `jwt-auth`, `oidc-auth`, `web-ui`, `spa`, `security`, `jwt` y `oidc`: define como se autentica el servicio y no puede convivir con otra cadena.
- Requiere `includeSample=false`: el ejemplo no trae tokens de prueba.
- Va en el archetype y no en un starter: es una cadena de seguridad (la usa la aplicacion, no se configura por propiedades).

## Consecuencias
- Un tercer servicio que valida se genera ya protegido, sin copiar clases.
- Sigue siendo HS256 con secreto compartido (ADR-U4-003 del lab): cuando identity publique JWKS (RS256), esta opcion pasa a validar con la clave publica.
