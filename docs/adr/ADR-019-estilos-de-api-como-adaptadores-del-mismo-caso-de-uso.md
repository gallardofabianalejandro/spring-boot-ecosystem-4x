# ADR-019 — REST, GraphQL y gRPC como adaptadores de entrada del mismo caso de uso

**Estado:** aceptada (2026-12-13).

**Contexto.** Los servicios del ecosistema exponen REST. Hay casos reales donde otro estilo conviene: GraphQL para que un cliente pida solo los campos que usa o junte varias lecturas (BFF, front); gRPC para llamadas internas entre servicios (contrato binario, deadlines, streaming). Hoy el starter gRPC solo propaga el correlation-id y no hay nada de GraphQL; cada servicio que lo necesite repetiria la seguridad, el contrato de errores y la trazabilidad a mano.

**Decision.**
1. **El estilo de API es un adaptador de entrada, no una arquitectura distinta.** REST, GraphQL y gRPC viven en `api/` (o `api/graphql`, `api/grpc`) y llaman a los mismos puertos de entrada (`domain/port/in`). El dominio y los casos de uso no saben cual los invoca. REST sigue siendo el valor por defecto.
2. **Opt-in por capacidad y por configuracion**: capacidades `graphql` y `grpc` en el catalogo/archetype (se agregan al generar) y, ya agregadas, se encienden o apagan con `app.infra.graphql.enabled` y `app.infra.grpc.enabled` sin tocar codigo. Un servicio puede exponer varios estilos a la vez.
3. **Lo transversal es igual en los tres estilos** y lo aportan los starters, no cada servicio:
   - Autenticacion: el mismo JWT (Bearer) validado con el mismo decoder (JWKS o secreto). En GraphQL lo cubre la cadena HTTP; en gRPC un interceptor de servidor lee `authorization` de la metadata.
   - Correlation-id: `x-request-id` (HTTP, GraphQL) o metadata `x-request-id` (gRPC) al MDC.
   - Contrato de errores: una excepcion de dominio produce el mismo codigo de negocio en los tres (RFC 9457 `code` en REST; `extensions.code` en GraphQL; `Status` + `ErrorInfo.reason` en gRPC). La tabla excepcion -> codigo -> status HTTP/gRPC es una sola.
   - Idempotencia y deadlines: `Idempotency-Key` como header HTTP o metadata gRPC; los clientes gRPC llevan un deadline por defecto configurable.
4. **Clientes (salientes) con transporte seleccionable por configuracion**: el puerto de salida del dominio no cambia; hay un adaptador REST (`@HttpExchange`) y otro gRPC (stub), y una propiedad por cliente (`app.clients.<nombre>.transport=rest|grpc`) elige cual se registra. El starter gRPC aporta el interceptor de cliente (request-id, token, deadline).
5. **GraphQL protegido por defecto**: limite de profundidad y de complejidad de consulta, introspeccion y GraphiQL apagados con perfil de produccion, errores sin trazas internas.
6. **Sin generador propio de codigo**: el contrato (`.graphqls`, `.proto`) se escribe a mano y es la fuente de verdad; los tests de contrato lo validan.

**Alternativas.** Un modulo "transporte" unico con abstraccion propia sobre REST/GraphQL/gRPC (descartada: reinventa lo que Spring ya da y esconde las diferencias que importan); dejar que cada servicio lo resuelva (descartada: se repite la seguridad y los errores y divergen); gRPC-Web/Connect para el navegador (fuera de alcance).

**Consecuencias.** Mas superficie que mantener en los starters y el archetype, a cambio de que agregar un estilo a un servicio sea una capacidad mas y no un proyecto. Cada estilo sigue necesitando sus tests de contrato; la tabla de errores unica evita que el mismo fallo se vea distinto segun el cliente. Los clientes gRPC requieren que el servicio destino exponga el `.proto`: el contrato se versiona junto al servicio.
