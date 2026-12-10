# SDD-013: monolito modular, schema por modulo, cache y escalado

- Estado: completo (2026-12-09). Origen: lab 1 del curso de microservicios, etapa 3.

## Contexto
El lab paso de 3 capas a un monolito modular (catalog, basket, ordering, identity) con un schema de BD por modulo y, a
continuacion, cache Redis y varias instancias. Cada punto mostro algo que el archetype no cubria.

## Hecho
| Tema | Cambio |
|---|---|
| Limites entre modulos | `ModuleBoundariesTest` (ArchUnit) en el archetype con `modules`: desde afuera un modulo solo se usa por `domain.model` y `domain.port.in`. Complementa a `ModularityTest` (Modulith) |
| Dominio y Modulith | La regla `domainIsIsolated` exceptua `org.springframework.modulith..` para poder marcar `@NamedInterface` / `@ApplicationModule` |
| Idempotencia con schema | `JdbcIdempotencyStore` acepta la tabla (con schema opcional) por `app.infra.persistence.idempotency.table-name`; se valida el identificador porque se concatena en el SQL; el upsert usa alias en lugar del nombre calificado |

## Completado despues (2026-12-09)
| Tema | Cambio |
|---|---|
| Schema por modulo | Opcion `module-schemas` (requiere `modules` y `persistence`): `@Table(schema)`, `db/migration/<modulo>/`, `new_entity` los respeta y `ModuleSchemasTest` lo verifica |
| Menu | La opcion sale de `catalog.json`; no hizo falta tocar `new_service_ui.py` |
| Cache con degradacion | Con `redis`, `CacheConfig` registra el error y sigue; timeouts por defecto 5 s (`REDIS_TIMEOUT`, `REDIS_CONNECT_TIMEOUT`) |
| Render | El blueprint generado ya incluia el Key Value |
| ArchUnit | `ModuleBoundariesTest` corre en el smoke por modulos del CI |

## Pendiente (no implementado)
1. `@Cacheable` en el CRUD de ejemplo: descartado (mostraria datos viejos al editar). La convencion de `Cache-Control` quedo en el README generado.
2. Release 2.6.0: publica estas opciones.
3. `module-schemas` es para servicios nuevos: no migra tablas de uno ya desplegado.

## Hallazgos del lab
- Un modulo reusaba una clase de persistencia de otro (`CartItemEmbeddable`); javac lo rechazo por visibilidad antes de que Modulith corriera. Cada modulo debe tener sus propios mapeos aunque sean iguales.
- Los handlers de errores no pueden vivir todos en `shared` (crearia ciclos): cada modulo tiene el suyo y comparten una fabrica de Problem Details.
- Los controllers se marcan con una anotacion (`@ApiV1`) para que los handlers de los modulos no capturen controllers ajenos (auth).
