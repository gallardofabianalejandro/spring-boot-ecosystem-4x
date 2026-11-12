# Changelog

## [2.0.0] - 2026-10-13

### Added
- `IngestionService`: chunking determinista, ids por hash de contenido, estado `PENDING/DONE` en `rag_ingestion`.
- `RagService`: retrieval con umbral; sin contexto no llama al modelo.
- Script Flyway repetible `R__rag_ingestion.sql`.
