# vectorstore-spring-boot-starter

`VectorStore` de Spring AI sobre **pgvector** (Cloud SQL PostgreSQL 15+) con esquema por Flyway. Decision: `docs/adr/ADR-004`.

## Uso

```xml
<dependency>
    <groupId>com.nacionservicios.emv</groupId>
    <artifactId>vectorstore-spring-boot-starter</artifactId>
</dependency>
<!-- Embeddings locales sin red ni costo (opcional, trae PyTorch nativo): -->
<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-starter-model-transformers</artifactId>
</dependency>
```

Inyectar el puerto `SemanticStore` (`upsert`, `search`, `deleteBySource`); el codigo de negocio no depende de Spring AI.

## Esquema

El script `db/vectorstore/R__ai_vector_store.sql` es **repetible e idempotente** (`IF NOT EXISTS`), asi que no choca
con el versionado de migraciones del servicio. El starter agrega por defecto `classpath:db/vectorstore` a
`spring.flyway.locations`; **si el servicio define sus propias `locations`, debe sumar `classpath:db/vectorstore`**.
`initialize-schema` queda en `false` (el autocreado de Spring AI no se usa). Tabla: `vector_store`. Requiere la
extension `vector` (Cloud SQL la soporta).

## Properties (`app.infra.vectorstore`)

| Property | Default | Detalle |
|---|---|---|
| `enabled` | `true` | |
| `dimensions` | `384` | debe coincidir con el modelo de embeddings (all-MiniLM-L6-v2 = 384). Cambiarla exige reindexar |

Defaults aplicados con baja precedencia: indice `HNSW`, distancia coseno.

## Embeddings locales en el banco (sin internet)

El starter ONNX descarga el modelo y el tokenizer de GitHub y las librerias nativas de `publish.djl.ai` en el primer
arranque. Sin salida a internet hay que precargarlos y apuntar a archivos locales:
`spring.ai.embedding.transformer.onnx.model-uri=file:/ruta/model.onnx` y `spring.ai.embedding.transformer.tokenizer.uri=file:/ruta/tokenizer.json`.

## Tests

`PgVectorSemanticStoreTest` usa `pgvector/pgvector:pg16` real (Docker) con un modelo de embeddings determinista de test.
