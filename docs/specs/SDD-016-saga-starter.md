# SDD-016 — Starter `saga` (orquestacion embebida)

**Estado:** aprobado para implementar (ADR-018, 2026-12-13).

## Problema
Una operacion de negocio que toca varios servicios (reservar stock, cobrar, confirmar pedido) no puede ser una transaccion. Hoy cada servicio la coordinaria a mano, sin persistir el progreso ni compensar de forma uniforme.

## Alcance
- Starter `saga-spring-boot-starter` (Spring JDBC + Jackson 3), inerte sin `JdbcTemplate`.
- API: `SagaDefinition.named(tipo, Datos.class)` con `step(nombre).action(...).compensation(...)`, `pivot()`, `awaits(nombre, timeout)`; `SagaOrchestrator.start(def, businessKey, datos)`, `signal(id, nombre, datos)`, `resume(id)`, `find(id)`, `stuck()`.
- Persistencia: `saga_instances` (id, type, business_key, status, step_index, data JSON, attempts, next_run_at, locked_until, deadline_at, last_error, version, created_at, updated_at) con unico `(type, business_key)`; `saga_step_log` (saga_id, step, kind, outcome, error, at).
- Estados: RUNNING, WAITING, COMPENSATING, COMPLETED, COMPENSATED, FAILED.
- Trabajador (`SagaRunner`, SmartLifecycle): toma sagas vencidas con lease y `FOR UPDATE SKIP LOCKED`, ejecuta un paso fuera de la transaccion de reclamo y registra el resultado con control de version.
- Reintentos transitorios con backoff exponencial (propiedades `app.infra.saga.*`: poll-interval, batch-size, lease, max-attempts, initial-backoff, max-backoff).
- Contexto del paso: `sagaId`, datos, nombre del paso y `idempotencyKey()` = `sagaId:paso`.

## Fuera de alcance
Versionado de definiciones en vuelo (se documenta: no cambiar el orden de pasos con sagas activas; adaptador a motor durable para eso), UI, subsagas, publicacion automatica de eventos de ciclo de vida.

## Reglas de ejecucion
1. Paso OK: guarda datos nuevos y avanza. Si era el ultimo: COMPLETED.
2. `SagaStepFailedException` en un paso previo al pivote (o en el pivote): pasa a COMPENSATING y ejecuta, en orden inverso, las compensaciones de los pasos ya completados; cada compensacion transitoria se reintenta; si una compensacion agota intentos queda FAILED. Al terminar: COMPENSATED.
3. Excepcion no de negocio: reintento con backoff; al agotar `max-attempts`: antes del pivote se trata como fallo de negocio (compensa); despues del pivote queda FAILED.
4. Pasos posteriores al pivote no tienen compensacion y un fallo de negocio ahi deja FAILED (no se puede deshacer).
5. `awaits`: la saga queda WAITING hasta `signal` con ese nombre (guarda los datos recibidos y avanza) o hasta el timeout (fallo de negocio: compensa). Una senal duplicada o tardia es ignorada.
6. `start` con el mismo (tipo, businessKey) devuelve la misma saga.
7. Un trabajador caido: vence el lease y otro retoma el mismo paso (at-least-once; los pasos son idempotentes).

## Criterios de aceptacion (PostgreSQL real, tests sin Thread.sleep)
1. Camino feliz: pasos en orden, COMPLETED, log completo.
2. Fallo de negocio en el paso N: compensa 1..N-1 en orden inverso, COMPENSATED, y el paso N no se compensa.
3. Fallo transitorio: reintenta con backoff y termina bien; agotado antes del pivote compensa.
4. Despues del pivote: reintenta hasta completar; agotado queda FAILED; `resume` lo retoma.
5. Compensacion que falla una vez: se reintenta y completa; que agota intentos: FAILED.
6. awaits: queda WAITING; `signal` avanza; timeout compensa; senal duplicada ignorada.
7. start idempotente por businessKey.
8. Dos orquestadores concurrentes: cada paso se ejecuta una vez en operacion normal; con lease vencido otro retoma.
9. Autoconfiguracion (presente, `enabled=false`, bean propio, inerte sin JDBC) y arranque/parada ordenada.
