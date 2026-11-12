# Changelog

## [2.0.0] - 2026-10-13

### Added
- Puerto `SemanticStore` (`upsert` idempotente por id, `search` con umbral, `deleteBySource`) sobre `VectorStore` de Spring AI 2.0.1.
- Script Flyway repetible `R__ai_vector_store.sql` (extension vector, tabla, indice HNSW coseno) con dimension parametrizable.
- Defaults de baja precedencia: `initialize-schema=false`, HNSW, coseno, dimension unica para script y store.
