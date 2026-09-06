# Changelog

## [2.0.0] - 2026-09-06

### Added
- Initial release of gcp-bigquery-spring-boot-starter
- `AbstractBigQueryJobService` for executing BigQuery jobs with error handling and statistics
- `AbstractBigQueryRepository` with query builders, parameter safety, and data extraction helpers
- `AbstractGcsJsonLoader` with async support, virtual threads, and safe loading methods
- Models: `GcsLocation`, `LoadResult`, `SortCriteria`
- `GcpBigQueryProperties` record for configuration
- `GcpBigQueryAutoConfiguration` with conditional BigQuery bean registration
- Configuration metadata for IDE support
- Tests with `ApplicationContextRunner` pattern
- Marker subclass pattern test for custom BigQuery beans
