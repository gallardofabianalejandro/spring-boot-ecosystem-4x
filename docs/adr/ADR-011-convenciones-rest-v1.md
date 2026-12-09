# ADR-011: Convenciones de la API REST v1

- Estado: aceptada (2026-12-09), validada en el lab 1 (eshop) — ver SDD-011

## Contexto
Cada servicio decidia por su cuenta formato de errores, paginacion, montos y versionado.

## Decision
- Prefijo `/api/v1`; la autenticacion queda en `/api/auth` (fuera de v1).
- Errores `application/problem+json` (RFC 9457) con `errorCode` estable, `timestamp` y `fieldErrors` en validacion (422).
- Montos como string decimal. Paginacion `page` (desde 0) y `size` (max 100).
- El usuario sale siempre del token; un recurso ajeno responde 404.
- Registro abierto controlado por `APP_AUTH_REGISTRATION_ENABLED` (apagado fuera de laboratorios).

## Alternativas descartadas
- Montos como number JSON (pierden precision); 403 para recursos ajenos (revela que existen); paginacion sin tope.

## Consecuencias
- El front decide por `errorCode`, no por texto. Los starters de errores deben producir esta forma (hoy el lab la arma en su propio handler).
