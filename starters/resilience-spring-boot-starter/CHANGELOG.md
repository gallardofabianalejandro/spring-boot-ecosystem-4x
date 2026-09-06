# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [2.0.0] - 2026-09-06

### Added
- Initial release for Spring Boot 4 / Java 25
- Conditional autoconfiguration of Resilience4j (only active if resilience4j-spring-boot4 is in classpath)
- Support for circuit breakers, retries, rate limiters, and bulkheads
- ResiliencePlatformProperties for configuration
- ApplicationContextRunner tests for Spring Boot autoconfiguration
- Documentation for Spring Framework 7's native @Retry declarative support

### Changed
- (First release)

### Fixed
- (No fixes)

### Removed
- (No removals)
