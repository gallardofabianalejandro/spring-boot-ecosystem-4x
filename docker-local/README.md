# docker-local

Dependencias locales del ecosistema para pruebas manuales. **Solo desarrollo**: credenciales y secretos
de este directorio son de prueba y no deben usarse fuera de la maquina local.

## Keycloak

```bash
docker compose -f docker-local/compose.yml up -d keycloak
docker compose -f docker-local/compose.yml down        # apagar (el realm se reimporta al arrancar)
```

Mientras corre, Docker Desktop y WSL consumen memoria: apagar con `down` y cerrar Docker Desktop al terminar.

| Dato | Valor |
|------|-------|
| Consola admin | http://localhost:8180 — `admin` / `admin` |
| Realm | `ecosystem` |
| Issuer (para `issuer-uri`) | `http://localhost:8180/realms/ecosystem` |
| Cliente SPA | `ecosystem-spa` — publico, Authorization Code + PKCE (S256), redirect `http://localhost:4200/*` |
| Cliente API | `ecosystem-api` — confidential, secret `dev-only-secret`, client credentials y password grant |
| Usuarios | `user` / `user` (rol `USER`), `admin` / `admin` (roles `USER`, `ADMIN`) |

Obtener un token de prueba:

```bash
curl -s -d "grant_type=password&client_id=ecosystem-api&client_secret=dev-only-secret&username=user&password=user" \
  http://localhost:8180/realms/ecosystem/protocol/openid-connect/token
```

## Estado

El realm y el compose estan listos, pero la capacidad `keycloak` (starter + modo `keycloak` de
`app.infra.security.mode`) todavia no existe: ver `docs/specs/SDD-004-spa-angular-jwt.md`.
No se levanto el contenedor ni se probo la importacion del realm contra Keycloak real: lo unico
verificado es que el JSON y el compose son sintacticamente validos.
