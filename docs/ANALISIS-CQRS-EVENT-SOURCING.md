# CQRS y Event Sourcing: qué hay y dónde usarlo

![Diagrama](diagrams/04-cqrs-event-sourcing.png)

## Qué se hizo
- CQRS no lleva starter: es cómo se organizan comandos y consultas. Read model, Inbox y outbox ya estaban.
- Starter nuevo eventsourcing: EventStore append-only con versión por stream, rehidratación y lectura global.
- Capacidad eventsourcing del archetype (requiere persistence, no combina con module-schemas): dependencia, migración V8 y propiedades, sin ejemplo.
- Documentación: ADR-020, receta CQRS y Event Sourcing, README del starter, pregunta nueva en platform-architect.

## Dónde incorporarlo en el lab
| Servicio | Situación | Recomendación |
|---|---|---|
| ordering | El estado del pedido se sobrescribe (PENDING, CONFIRMED...); la saga guarda su avance, no un historial de negocio | Primer candidato: historial del pedido |
| payment | El estado del pago se sobrescribe | Segundo: auditoría de pagos. Si solo importa auditar, alcanza una tabla de historial |
| catalog | Ya tiene una proyección (ranking de ventas) | CQRS sí; Event Sourcing no |
| stock | Muchos pedidos compiten por el mismo producto | No: un stream por producto daría conflictos de versión |
| basket | Dato de vida corta | No |
| gateway, bff, identity | No son dueños de un historial de negocio que lo pida | No |

## Probado
- 12 pruebas del starter, con PostgreSQL real (incluye 4 escritores compitiendo).
- Pruebas de las herramientas del repo y casos negativos del archetype.
- Servicio generado con persistence, outbox, kafka y eventsourcing: compila y pasa sus tests.
- Prueba temporal en ese servicio: el EventStore se registra y lee y escribe contra la migración.

## Límites
- No publicado: sin release, los servicios del lab todavía no pueden usarlo desde GitHub Packages.
- Sin snapshots, sin borrado de datos personales y sin suscripción en vivo sobre el almacén.
- ConcurrentAppendException no se traduce sola a 409: la mapea cada servicio.
- Ningún servicio lo usa todavía; la demo del lab queda para después del video.

Pendiente: contrastar con dónde lo aplica el autor del curso.
