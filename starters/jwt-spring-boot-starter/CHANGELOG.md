# Changelog

## [2.0.0] - 2026-11-12

### Added
- Starter inicial de autenticacion JWT HS256 sobre Nimbus (SDD-004, fase 1) con Boot 4.1.2 / Java 25.
- `JwtTokenService` (emision/validacion de access y refresh, con tipo, emisor y vencimiento) y `JwtAuthFilter`.
- Activacion solo con `app.infra.security.mode=jwt`; secreto obligatorio de 32 bytes o mas, sin valor por defecto.
