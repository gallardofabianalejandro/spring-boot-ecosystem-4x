# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [2.0.0] - 2026-09-06

### Added

- Initial release for Spring Boot 4.x ecosystem
- `PlatformPostgresContainer`: PostgreSQL 16 Alpine container for integration testing via Testcontainers
- `AutoConfigurationTestSupport`: Utilities for testing Spring Boot auto-configuration properties
- Testcontainers integration for database-backed integration testing
- JUnit 5 integration for Testcontainers
