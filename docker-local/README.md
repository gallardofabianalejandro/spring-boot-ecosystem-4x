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

Verificado el 2026-11-12 contra Keycloak 26.8.2 real: el realm se importa, el compose queda `healthy`,
`user` y `admin` obtienen token por password grant con los roles esperados (`USER` / `ADMIN`),
`ecosystem-api` obtiene token por client credentials y el cliente `ecosystem-spa` acepta el flujo con PKCE.
El primer arranque puede tardar 2 minutos con la maquina cargada (por eso `start_period: 120s`).

Correcciones de esa prueba: los usuarios necesitan `firstName`/`lastName` (Keycloak 26 los exige,
sin ellos el login da `Account is not fully set up`).

La capacidad `keycloak` (starter + modo `keycloak` de `app.infra.security.mode`) todavia no existe:
ver `docs/specs/SDD-004-spa-angular-jwt.md`. Falta probar el login por navegador del SPA (no hay SPA aun).
