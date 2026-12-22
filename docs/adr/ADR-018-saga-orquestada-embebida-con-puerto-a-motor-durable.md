# ADR-018 — Saga orquestada y embebida, con puerto a un motor de ejecucion durable

**Estado:** aceptada (2026-12-13), tras revisar el estado del arte (Microsoft Learn, microservices.io, Temporal, Restate, Stripe, Airbnb).

**Contexto.** El proyecto final del lab incluye pedido, pago y stock: una operacion que toca varios servicios sin transaccion distribuida. Ya existen outbox (ADR-017) e idempotencia por request con resultado guardado. Falta coordinar los pasos y compensar.

**Lo que dice el mercado.**
- Mas de 3 a 5 pasos: orquestacion; la coreografia queda para avisos simples entre equipos.
- Flujos largos, con timers o intervencion humana: motor de ejecucion durable (Temporal con replay determinista, Restate con log durable, DBOS con checkpoints en Postgres) o BPMN (Camunda).
- Reglas comunes: cada paso y cada compensacion idempotentes; hay un pivote (antes se compensa, despues se reintenta hasta completar); la compensacion se registra antes de ejecutar el paso; una compensacion que falla no frena a las demas; se persiste el progreso; fallo transitorio se reintenta, fallo de negocio compensa.
- Pagos: guardar la primera respuesta, exigir mismos parametros con la misma clave (Stripe), lock por clave (Airbnb).

**Alternativas.**
| Opcion | A favor | En contra |
|---|---|---|
| Coreografia pura | Sin coordinador | Flujo disperso, ciclos, dificil de depurar a partir de 4 pasos |
| Motor externo (Temporal/Restate/Camunda) | Timers, versionado, UI, escala | Componente nuevo que operar y aprender; el lab y los servicios chicos no lo justifican |
| Libreria externa embebida (Eventuate Tram) | Probada | Modelo propio de mensajes y tablas; duplica outbox e idempotencia que ya tenemos |
| **Starter propio embebido (elegida)** | Sin infraestructura nueva; reutiliza outbox e idempotencia; un solo contrato | Hay que mantener el motor y sus pruebas de fallo |

**Decision.**
1. Starter `saga`: orquestacion con maquina de estados persistida en PostgreSQL (`saga_instances` + `saga_step_log`), definida de forma declarativa (pasos, compensaciones, pivote, espera de senal con timeout).
2. Semantica: excepcion de negocio (`SagaStepFailedException`) compensa en orden inverso; cualquier otra excepcion es transitoria y se reintenta con backoff acotado; pasos posteriores al pivote no compensan: se reintentan y, agotados los intentos, la saga queda `FAILED` para intervencion manual (`resume`).
Ampliacion (2026-12-21): con resultado incierto (intentos agotados, plazo vencido o cancelacion de un paso ya intentado) se compensa tambien el paso actual; y `SagaContext.onCommit` permite escrituras locales, como el outbox, en la transaccion que guarda el avance, sin que la saga dependa del outbox.
3. Un trabajador por saga con lease (`locked_until`) y `FOR UPDATE SKIP LOCKED`: varias instancias no se pisan; si una muere, otra retoma y re-ejecuta el paso, por eso los pasos deben ser idempotentes (el contexto entrega una clave `sagaId:paso` para usarla hacia el proveedor).
4. Arranque idempotente por `(tipo, businessKey)`.
5. El contrato (`SagaDefinition`, `SagaOrchestrator`) no expone la tabla: un adaptador a Temporal o Restate se agrega cuando un caso real exija timers largos, versionado de flujos o intervencion humana, sin cambiar las sagas escritas.
6. Coreografia solo para avisos (`OrderPlaced`), no para flujos con compensacion.

**Consecuencias.** Pedido, pago y stock se escriben una vez y se prueban con fallos en cada paso. Costo: un motor propio chico (con pruebas de concurrencia, caida de trabajador y compensacion fallida). No cubre flujos de dias con versionado: ahi corresponde el adaptador a un motor durable.
