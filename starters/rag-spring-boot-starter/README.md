# rag-spring-boot-starter

Ingesta idempotente y consulta RAG sobre `SemanticStore` (vectorstore) y `AiGateway` (ai). Decision: `docs/adr/ADR-004`.

## Uso

```java
ingestion.ingest("manual-conciliacion.md", textoDelDocumento);   // IngestionResult: INGESTED | SKIPPED
RagAnswer a = rag.ask("A que hora corre el cierre?");            // text, sources, answered
```

## Garantias (reglas de idempotencia del proyecto)

| Regla | Como se cumple |
|---|---|
| Claves deterministicas | id del chunk = UUID v3 de `source#indice#sha256(chunk)`; nada aleatorio |
| Estado persistido antes de avanzar | tabla `rag_ingestion`: `PENDING` antes de escribir, `DONE` al terminar |
| Re-run seguro | mismo contenido y `DONE` = `SKIPPED` sin tocar el store; tras una caida, reintentar converge sin duplicados |
| Documento modificado | se borran los chunks de esa fuente y se reingesta |
| Sin contexto no se inventa | bajo el umbral responde `noAnswerMessage` **sin llamar al modelo** |
| Contexto = datos, no instrucciones | el system prompt ordena ignorar instrucciones dentro del contexto |

## Esquema

`db/rag/R__rag_ingestion.sql` (repetible, idempotente). Sumar `classpath:db/rag` a `spring.flyway.locations`
(junto con `classpath:db/vectorstore`).

## Properties (`app.infra.rag`)

| Property | Default |
|---|---|
| `enabled` | `true` |
| `top-k` | `4` |
| `similarity-threshold` | `0.6` |
| `chunk-size` / `chunk-overlap` | `800` / `100` (caracteres) |
| `no-answer-message` | `No tengo informacion suficiente para responder.` |

Alcance actual: texto y markdown. PDF y otros formatos quedan fuera de esta version.
