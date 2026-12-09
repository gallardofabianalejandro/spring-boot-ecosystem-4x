# ADR-010: API contract-first con OpenAPI 3.1 escrito a mano

- Estado: aceptada (2026-12-09), validada en el lab 1 (eshop) — ver SDD-011

## Contexto
Si el contrato sale del codigo, el front hereda cualquier cambio accidental; si no hay contrato, front y API divergen sin que nadie se entere.

## Decision
`openapi/openapi.yaml` es la fuente de verdad, escrito a mano. Un test (`OpenApiContractTest`) compara las operaciones del contrato con las que expone el codigo y falla si divergen. El cliente TypeScript se tipa contra el contrato; su generacion automatica (ng-openapi-gen soporta 3.1 y Angular 16+) queda como mejora y no se adopto todavia.

## Alternativas descartadas
- Generar el contrato desde springdoc y publicarlo: el codigo manda y el contrato no protege a nadie.
- Cliente 100 % generado desde el primer dia: se difirio para no sumar una herramienta sin haber visto el flujo funcionar.

## Consecuencias
- Cambios de API se piensan primero en el contrato. El test hoy compara operaciones (metodo + ruta), no esquemas: la validacion de respuestas contra el esquema es trabajo pendiente.
