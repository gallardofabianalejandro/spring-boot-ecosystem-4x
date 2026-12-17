# Changelog

## [2.22.0] - 2026-12-17

### Added
- `WebhookVerifier` (HMAC-SHA256 sobre bytes crudos, tolerancia de reloj), `WebhookInbox` (idempotente por proveedor + id de evento), `WebhookController` `POST /webhooks/{proveedor}` y autoconfiguracion `app.infra.webhook.*`.
