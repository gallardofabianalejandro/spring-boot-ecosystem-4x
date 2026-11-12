# Changelog

## [2.0.0] - 2026-10-13

### Added
- `DecisionGateway` con preguntas `Noul`/`Choice`/`Score` y respuestas tipadas (+ `Undecided`).
- Proveedores `rules` (default), `llm` y `jev` (HTTP, un solo intento, timeout 2s).
- Allowlist de campos y redaccion obligatorias con proveedor externo, umbral `min-confidence`, fallback a `rules`.
- Metricas `decision.duration`, `decision.answers`, `decision.fallback`.
