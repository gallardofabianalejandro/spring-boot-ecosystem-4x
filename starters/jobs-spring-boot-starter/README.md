# jobs-spring-boot-starter

Cola de trabajos en PostgreSQL con lease: reclama con `FOR UPDATE SKIP LOCKED`, ejecuta el handler fuera de la transaccion, reintenta con backoff y retoma el trabajo de un worker que murio. Sin infraestructura nueva.

## Uso
```java
@Component
class MailHandler implements JobHandler {
    public String type() { return "send-mail"; }
    public void handle(JobContext c) { mailer.send(c.payload(), c.idempotencyKey()); }
}

jobQueue.enqueue("send-mail", "pedido-42", payload);              // idempotente por (tipo, dedupeKey)
jobQueue.enqueueAt("send-mail", null, payload, Instant.now().plusSeconds(60));
jobQueue.stuck();                                                 // los FAILED, para una persona
jobQueue.retry(id);
```

## Reglas
- El handler **debe ser idempotente**: si el worker muere o el lease vence, otro ejecuta el trabajo de nuevo. Hacia un tercero usar `JobContext.idempotencyKey()`.
- El `lease` debe superar la duracion maxima del handler; si no, dos workers lo ejecutan a la vez (el resultado del tardio se descarta por version, el efecto no).
- Una excepcion es un intento fallido: backoff exponencial; agotados `max-attempts` queda `FAILED`. Sin handler para el tipo: `FAILED` con el motivo.
- Para varios pasos con compensacion usar `saga`; esto es para trabajos sueltos.

## Configuracion (`app.infra.jobs.*`)
`enabled` (true), `poll-interval` (500ms), `batch-size` (10), `lease` (30s), `max-attempts` (5), `initial-backoff` (1s), `max-backoff` (1m). Tabla: `db/jobs/jobs_tables.sql`.
