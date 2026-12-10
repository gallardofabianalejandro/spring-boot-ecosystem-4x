# SDD-014: escalado en local (opcion scale-local)

- Estado: completo (2026-12-10). Origen: unidad de escalabilidad del lab eShop.

## Que genera
`compose.scale.yml` (incluye `compose.yml`), `scale/nginx/` (6 formas de reparto), `scale/smoke.js` (k6) y las tareas
`scale_up`, `load`, `scale_down`.

```mermaid
flowchart LR
  k6 --> nginx[nginx :8088]
  nginx --> a1[api-1]
  nginx --> a2[api-2]
  a1 --> deps[(PostgreSQL / Redis / Mongo / RabbitMQ)]
  a2 --> deps
```

## Variantes evaluadas
| Variante | Que pasa | Decision |
|---|---|---|
| Sin `persistence` | Cada instancia tendria sus datos en memoria | El archetype aborta |
| `jwt-auth`, `spa` | API sin estado | Round robin |
| `web-ui` | La sesion vive en memoria | Reparto por defecto `ip-hash` |
| `redis`, `mongo`, `jms`, `mail` | Dependencia compartida | Se apunta al nombre del servicio |
| `kafka`, `oidc-auth` | Anuncian direcciones `localhost` | El archetype aborta; pendiente |
| Tareas programadas | Corren en las dos instancias | Advertencia en el README: lock distribuido |

## No va al template
- Escenario de negocio de la carga: depende de cada dominio; `smoke.js` solo golpea una ruta.
- Autoescalado: es de la plataforma (Kubernetes HPA, Render pago), no de compose.

## Validacion
`smoke_archetype.py` corre `docker compose config` y `nginx -t` para cada reparto en las filas `scale-local*`.
Medicion de referencia (lab, 40 usuarios, 1 CPU por instancia): 166 peticiones/s con una instancia y 335 con dos.
