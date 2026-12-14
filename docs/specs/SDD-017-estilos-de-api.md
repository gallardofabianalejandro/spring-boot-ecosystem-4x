# SDD-017 — Estilos de API: GraphQL y gRPC como opciones del servicio

Estado: implementado. Decision en [ADR-019](../adr/ADR-019-estilos-de-api-como-adaptadores-del-mismo-caso-de-uso.md).

## 1. Problema
Solo REST era de primera clase. Un servicio que necesitaba GraphQL o gRPC repetia a mano la seguridad, el contrato de errores y la trazabilidad, y cada uno los resolvia distinto.

## 2. Alcance
- **graphql-spring-boot-starter** (nuevo): errores de dominio con `extensions.code`, limites de profundidad y complejidad, introspeccion y GraphiQL apagados en produccion, correlation-id.
- **grpc-spring-boot-starter** (ampliado): validacion de JWT en la metadata, errores de dominio a Status + ErrorInfo, interceptor de cliente (request-id, token, deadline), canales por nombre con reintento solo en UNAVAILABLE, idempotency-key.
- **error-handling-spring-boot-starter**: `DomainErrorCatalog`, tabla unica excepcion -> code -> status HTTP y gRPC, usada por los tres estilos.
- **Archetype**: capacidades `graphql` y `grpc`, con ejemplo opcional (`includeSample`) que llama a los mismos puertos de entrada que el REST.
- Fuera de alcance: federation, subscriptions, gRPC-Web, generacion de clientes a partir del contrato.

## 3. Reglas
- El adaptador de cada estilo solo traduce: nunca contiene logica de negocio.
- Mismo JWT y mismo decoder en los tres estilos; sin token valido, 401 (HTTP, GraphQL) o UNAUTHENTICATED (gRPC).
- Una excepcion de dominio produce el mismo code de negocio en los tres. Una no mapeada no filtra mensaje ni traza.
- Cada estilo se apaga con `app.infra.<estilo>.enabled=false` sin tocar codigo.
- Un cliente saliente elige `rest` o `grpc` con `app.clients.<nombre>.transport`; el puerto de salida no cambia.

## 4. Pruebas
Cada starter con sus tests de unidad e integracion (GraphQlTester, gRPC in-process); `DomainErrorCatalog` con un caso por codigo; el archetype se valida generando proyectos con cuatro combinaciones de capacidades y corriendo `mvn verify` en cada uno, y el smoke de CI incluye las combinaciones con grpc.
