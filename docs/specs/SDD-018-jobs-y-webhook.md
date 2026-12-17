# SDD-018 — Starters `jobs` y `webhook`

**Estado:** implementado (2026-12-17). Cierra H4 (worker con lease) y H3 (webhooks) de la revision de huecos.

## Problema
- Cada servicio que necesita trabajos en segundo plano (correos, reintentos, reconciliaciones) reinventa la cola, el reintento y el reparto entre instancias; la `saga` resuelve flujos con compensacion pero es demasiado para un trabajo suelto.
- Los webhooks entrantes se reciben con `@RequestBody` ya parseado (la firma se calcula mal), se procesan dentro de la peticion (si cae, el evento se pierde) y no son idempotentes (el emisor reintenta).

## Alcance
- `jobs`: tabla `jobs` (UNIQUE tipo + dedupe_key), `JobQueue.runDue()` reclama con SKIP LOCKED y lease, handler fuera de la transaccion, resultado con control de version, backoff, `FAILED` con `retry` manual.
- `webhook`: HMAC-SHA256 sobre `timestamp.cuerpo` con bytes crudos, tolerancia de reloj, tabla `webhook_events` (UNIQUE proveedor + id de evento), 200 solo despues de guardar.
- Fuera de alcance: cron/programacion periodica (usar `enqueueAt`), firma asimetrica, reenvio de webhooks salientes.

## Pruebas
Postgres real: carrera de 8 workers sin duplicados, toma del lease con descarte del resultado tardio, reintento y agotamiento, entrega duplicada en paralelo con una sola fila, bytes no UTF-8 guardados exactos, cuerpo reserializado rechazado.
