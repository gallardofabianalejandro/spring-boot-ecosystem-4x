# ADR-016 — Modo `resource` en el starter de seguridad

**Estado:** aceptada (2026-12-13). Reemplaza en parte a ADR-015 ("la cadena de seguridad va en el archetype, no en un starter").

**Contexto.** Con `jwt-resource` generado por el archetype, catalog, basket y ordering tienen la misma `SecurityConfig` y `JwtResourceProperties` (3 copias que ya divergieron: HS256/JWKS). Cada cambio de seguridad obligaba a regenerar N servicios.

**Decisión.** El starter `security` suma el modo `resource`: `SecurityFilterChain` por defecto (stateless, `/api/**` autenticado, salud y documentación abiertas, `denyAll` para el resto, 401 sin token), reemplazable con `@ConditionalOnMissingBean`; rutas públicas por propiedad. El decoder es el de Boot (`spring.security.oauth2.resourceserver.jwt.jwk-set-uri`, `issuer-uri`) más validación de `aud` y converter de `roles` → `ROLE_*`. HS256 solo bajo propiedad explícita para local/test, marcado deprecado. La opción `jwt-resource` del archetype pasa a generar solo propiedades.

**Alternativas.** Mantener copias en el archetype (deriva); un starter nuevo (el modo encaja en `security`).

**Consecuencias.** Sin excepción de Taikai por `throws Exception` en los servicios; una sola implementación a auditar.
