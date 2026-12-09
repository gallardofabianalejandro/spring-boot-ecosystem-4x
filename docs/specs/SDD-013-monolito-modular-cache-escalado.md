# SDD-013: monolito modular, schema por modulo, cache y escalado

- Estado: parcial (2026-12-09). Origen: lab 1 del curso de microservicios, etapa 3.

## Contexto
El lab paso de 3 capas a un monolito modular (catalog, basket, ordering, identity) con un schema de BD por modulo y, a
continuacion, cache Redis y varias instancias. Cada punto mostro algo que el archetype no cubria.

## Hecho
| Tema | Cambio |
|---|---|
| Limites entre modulos | `ModuleBoundariesTest` (ArchUnit) en el archetype con `modules`: desde afuera un modulo solo se usa por `domain.model` y `domain.port.in`. Complementa a `ModularityTest` (Modulith) |
| Dominio y Modulith | La regla `domainIsIsolated` exceptua `org.springframework.modulith..` para poder marcar `@NamedInterface` / `@ApplicationModule` |
| Idempotencia con schema | `JdbcIdempotencyStore` acepta la tabla (con schema opcional) por `app.infra.persistence.idempotency.table-name`; se valida el identificador porque se concatena en el SQL; el upsert usa alias en lugar del nombre calificado |

## Pendiente (no implementado)
1. Opcion del archetype `module-schemas`: un schema y una carpeta de migraciones por modulo, y `@Table(schema)` en lo generado por `new_entity --module`. Hoy solo existe el test del lab (`ModuleSchemasTest`) como referencia.
2. Entrada en el menu (`tools/new_service_ui.py`, `capability_rules.py`) para esa opcion.
3. Convencion de cache HTTP (`Cache-Control`) y cache en la capa application con degradacion si Redis cae.
4. Bloque Key Value de Render en el blueprint generado.
5. Validar `ModuleBoundariesTest` en un servicio generado con `smoke_archetype` (necesita Docker; no se corrio).

## Hallazgos del lab
- Un modulo reusaba una clase de persistencia de otro (`CartItemEmbeddable`); javac lo rechazo por visibilidad antes de que Modulith corriera. Cada modulo debe tener sus propios mapeos aunque sean iguales.
- Los handlers de errores no pueden vivir todos en `shared` (crearia ciclos): cada modulo tiene el suyo y comparten una fabrica de Problem Details.
- Los controllers se marcan con una anotacion (`@ApiV1`) para que los handlers de los modulos no capturen controllers ajenos (auth).
