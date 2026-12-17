# webhook-spring-boot-starter

Recepcion de webhooks: firma HMAC-SHA256 sobre los bytes crudos, tolerancia de reloj contra replays y guardado durable e idempotente antes de responder 200.

## Uso
```yaml
app.infra.webhook.providers.pagos:
  secret: ${WEBHOOK_PAGOS_SECRET}      # de Secret Manager, nunca en el repo
  signature-header: X-Signature       # "sha256=<hex>" o solo hex
  timestamp-header: X-Timestamp       # segundos epoch
  event-id-header: X-Event-Id
  tolerance: 5m
```
Expone `POST /webhooks/pagos`. La firma es `HMAC-SHA256(secret, timestamp + "." + cuerpo)`.

```java
for (WebhookEvent e : inbox.pending(50)) {   // desde un JobHandler o un @Scheduled
    process(e.provider(), e.payload());
    inbox.markProcessed(e.id());
}
```

## Reglas
- La firma se verifica sobre los **bytes tal como llegaron**; reparsear o reserializar el JSON la invalida.
- Orden: proveedor desconocido 404, firma o fecha invalida 401, sin id de evento 400, guardado y recien ahi 200. Una entrega repetida (mismo proveedor + id) tambien responde 200 con `duplicate`, para que el emisor deje de reintentar.
- Procesar siempre desde la tabla, no en la peticion: si el proceso cae despues del 200 el evento sigue guardado. Para eso combinar con `jobs` o `saga` (por ejemplo `signal` de una saga que espera el pago).
- Rotacion de secretos: agregar un proveedor con el secreto nuevo y retirar el viejo cuando el emisor migre.

## Configuracion (`app.infra.webhook.*`)
`enabled` (true), `providers.<nombre>.{secret, signature-header, timestamp-header, event-id-header, tolerance}`. Tabla: `db/webhook/webhook_tables.sql`. Sin proveedores no expone ningun endpoint.
