# ADR-012: Concurrencia optimista (ETag/If-Match) e idempotencia (Idempotency-Key)

- Estado: aceptada (2026-12-09), validada en el lab 1 (eshop) — ver SDD-011

## Contexto
Dos pestañas o un doble clic pisaban cambios o duplicaban pedidos. El IdempotencyStore del core solo toma y libera claves: no guarda el resultado ni compara el cuerpo.

## Decision
- Carrito: `@Version` en la fila, ETag = version (0 si no existe), `If-Match` obligatorio (428 sin header, 412 desactualizado, 409 choque concurrente).
- Mutaciones con cantidad absoluta (PUT): repetirlas da el mismo resultado.
- Checkout: `Idempotency-Key` (UUID) obligatorio; la clave, el pedido y el borrado del carrito van en una sola transaccion; el pedido guarda la clave y una huella SHA-256 de la solicitud (reintento: 200 con el mismo pedido; misma clave con otro cuerpo: 422; en curso: 409 + Retry-After).
- La compuerta es un puerto de dominio (`IdempotencyGuard`) implementado sobre el `IdempotencyStore` JDBC del starter persistence.

## Alternativas descartadas
- Bloqueo pesimista: serializa y no escala. Clave sin huella: aceptaria reusar la clave con otros datos.

## Consecuencias
- Hallazgo corregido: la autoconfiguracion de persistence perdia contra el store en memoria del core (la clave no sobrevivia al reinicio); ahora se registra antes (test en PersistenceAutoConfigurationTest).
- 2026-12-09: `ETags` (ETag/If-Match) quedo en el starter de errores. `Idempotency-Key` ya tiene `IdempotencyStore` en core/persistence; el CRUD de ejemplo muestra la variante de id determinista. Sin ejemplo de ETag en el template: sin version en la entidad no seria concurrencia real.
