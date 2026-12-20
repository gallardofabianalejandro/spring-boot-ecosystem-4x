# ADR-020 — CQRS como patron, Event Sourcing como starter opt-in

**Estado:** aceptada (2026-12-20). Se apoya en ADR-017 (outbox e Inbox).

## Contexto
Hace falta poder usar CQRS y Event Sourcing sin imponerlos. El ecosistema ya tiene outbox, Inbox y `ReadModelRepository`; no tenia donde guardar eventos como fuente de verdad.

## Decision
1. **CQRS no lleva starter.** Es una forma de organizar casos de uso: comandos que escriben y consultas que leen un modelo aparte. Se documenta con una receta.
2. **Event Sourcing va en un starter nuevo, `eventsourcing`**: append-only en PostgreSQL, version por stream, rehidratacion y lectura global.
3. No se publica nada por si solo: para otros servicios se usa `outbox` en la misma transaccion. El evento guardado y el de integracion son contratos distintos.

## Alternativas descartadas
- **Meterlo en `persistence`:** lo cargarian todos los servicios con base y la mayoria no lo necesita.
- **Reusar la tabla del outbox:** se purga y no tiene version por stream; es una cola, no un historial.
- **Axon o EventStoreDB:** otra plataforma que operar antes de tener un servicio que lo pida.
- **Snapshots y suscripcion en vivo:** sin una medicion que los justifique.

## Consecuencias
- Rehidratar cuesta proporcional a los eventos del stream. Si se mide que pesa, agregar snapshots.
- `readAll` puede saltear eventos con escritores concurrentes: solo sirve para reconstruir, no para seguir en vivo.
- El historial es inmutable: cambiar la forma de un evento es un tipo nuevo, y borrar datos personales necesita diseño aparte (no incluido).
- `ConcurrentAppendException` todavia no se traduce solo a 409: lo mapea cada servicio.
