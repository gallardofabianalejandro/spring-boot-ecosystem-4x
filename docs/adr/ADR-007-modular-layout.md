# ADR-007: organizacion por modulos como opcion del archetype

- Estado: aceptada (2026-12-05)

## Contexto
El archetype solo organizaba por capas. Con varios dominios, las capas no impiden que se mezclen.

## Decision
Opcion `modules`: `<paquete>/<modulo>/{domain,application,infrastructure,api}`, con Spring Modulith 2.2 (limites
y ciclos), jMolecules 2026.0 (marcadores y reglas DDD) y las reglas hexagonales existentes. `shared` es un modulo
abierto sin logica de negocio. Sin la opcion, el servicio se genera como antes.

- `task arch_check` (determinista, tambien corre en `verify`) frena el build.
- `task arch_review` (agente, a demanda) opina y no frena nada.

## Pendiente
- `ModuleTablesTest` solo ve consultas escritas en literales contra tablas con `@Table(name)`; las claves foraneas en
  migraciones y las tablas sin entidad las revisa el agente.

## Incluido ademas
Generadores `new_module`, `new_aggregate`, `new_usecase`, `new_event` y, con `persistence`, el registro de
publicaciones de eventos (`spring-modulith-starter-jdbc` + migracion V3).
