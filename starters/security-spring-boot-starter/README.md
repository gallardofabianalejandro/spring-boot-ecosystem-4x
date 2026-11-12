# security-spring-boot-starter

Starter de seguridad basado en API-Key con filtro servlet y exclusión de rutas.
Consolida el patrón de autenticación por API-Key de dos fuentes:
- `reconciliation_reporting_svc` (ConfigurationProperties, forma recomendada)
- `TheOneReconcilliator` (Value, descartado)

## Características

- **Filtro de API-Key**: Valida header (por defecto `X-API-Key`) contra valor configurado.
- **Rutas excluidas**: Swagger UI, v3/api-docs, actuator, etc. no requieren API-Key.
- **Configuración por properties**: Patrón `@ConfigurationProperties` con defaults sensatos.
- **Spring Security integration**: Setea `UsernamePasswordAuthenticationToken` con `ROLE_API_USER`.

## Properties (`app.infra.security.*`)

| Property | Type | Default | Descripción |
|----------|------|---------|-------------|
| `app.infra.security.enabled` | Boolean | `true` | Activa el starter |
| `app.infra.security.api-key.enabled` | Boolean | `false` | Activa autenticación por API-Key |
| `app.infra.security.api-key.header-name` | String | `X-API-Key` | Nombre del header HTTP |
| `app.infra.security.api-key.value` | String | (ninguno) | Valor esperado de la API-Key. REQUERIDO si enabled=true |
| `app.infra.security.api-key.excluded-paths` | List<String> | swagger-ui/**, v3/api-docs/**, webjars/**, actuator/** | Rutas sin autenticación |

## Ejemplo de uso

### Configuración

```yaml
app:
  infra:
    security:
      api-key:
        enabled: true
        value: ${API_KEY_VALUE}  # Desde Secret Manager o env var
        excluded-paths:
          - swagger-ui/**
          - v3/api-docs/**
          - actuator/health
```

### En código

Si el filtro se registra correctamente, toda petición sin el header válido recibirá `401 Unauthorized`.

```bash
# Request sin API-Key
curl http://localhost:8080/api/data
# Response: 401 Unauthorized

# Request con API-Key válida
curl -H "X-API-Key: tu-clave" http://localhost:8080/api/data
# Response: 200 OK
```

## Notas de seguridad

- **NUNCA hardcodear `api-key.value`** — usar `Secret Manager` o variables de entorno.
- En desarrollo, considerar dejar `api-key.enabled=false` para no bloquear.
- Las rutas excluidas por defecto (swagger-ui, actuator) son apropiadas para todos los entornos.

## Cambios respecto de 3.x

- Puerto a Spring Boot 4.1.1 / Java 25.
- `spring-boot-starter-security` ahora `optional=true`.
- `@ConfigurationProperties` como patrón único (no `@Value`).
- Prefijo unificado: `app.infra.security` (antes disperso).

## Modo de autenticacion (`app.infra.security.mode`)

Un solo mecanismo activo por vez: `api-key` (default) o `jwt` (starter `jwt-spring-boot-starter`).
Con `mode=jwt` el filtro api-key no se registra aunque `api-key.enabled=true`. Un valor invalido hace
fallar el arranque. Se acepta `api-key` y `API_KEY`.

Los `excluded-paths` aceptan patrones con o sin `/` inicial (se normalizan). Hasta la correccion del 2026-11-12
los defaults no llevaban `/` y no excluian ninguna ruta real: swagger y actuator quedaban protegidos por la API-Key.
