# Servicio nuevo con la base en Neon

Capacidad `db-neon` (requiere `persistence`). La app usa PostgreSQL igual que siempre: en local y en los tests no cambia nada.

## Desplegar
1. Crear un proyecto en Neon por servicio (consola, o `neon projects create --name <servicio>`), en la region mas cercana al servicio de Render.
2. Iniciar sesion una vez: `npm i -g neon` y `neon login`.
3. En la carpeta del servicio: `task neon_env NEON_PROJECT=<id>`. Escribe `.env.neon` (ignorado por git) sin mostrar valores.
4. En Render, crear el Blueprint y cargar en *Environment* las cuatro variables de `.env.neon`. El `render.yaml` generado no crea base.
5. Desplegar. Flyway crea el esquema al arrancar, por la conexion directa.

No hay que activar nada en Neon: alcanza con la URL y las credenciales.

| Variable | Valor |
|---|---|
| `DB_URL` | JDBC con el host `-pooler` (la usa la app) |
| `DB_MIGRATION_URL` | JDBC directa (la usa Flyway) |
| `DB_USERNAME`, `DB_PASSWORD` | rol del proyecto |

## Limites
- Plan gratis: horas de computo y almacenamiento con tope por proyecto; verificar en https://neon.com/pricing.
- La base se suspende sin actividad. `outbox`, `saga` y `jobs` consultan cada 500 ms: un servicio encendido todo el mes la mantiene despierta. Subir `app.infra.outbox.poll-interval`, `app.infra.saga.poll-interval` o `app.infra.jobs.poll-interval` reduce consultas, pero para que se suspenda el servicio tiene que estar dormido.

## Cambiar de proveedor
La app solo lee `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` y `DB_MIGRATION_URL`: para otro PostgreSQL gestionado se cargan sus valores en esas variables. Un proveedor con particularidades propias se agrega como otra capacidad `db-<nombre>`.
