# Changelog

## [2.0.0] - 2026-10-13

### Added
- `AiGateway` / `SpringAiGateway` sobre `ChatClient` de Spring AI 2.0.1 (ADR-004).
- `RedactionService` (PAN con Luhn, email, CBU/CVU, CUIT/CUIL), activo por defecto.
- Retry solo en 429/5xx y circuit breaker (Resilience4j), metricas `ai.chat.duration` y `ai.tokens`.
- `ApiKeyLiteralGuard`: falla el arranque con una API key literal en archivos de configuracion.
