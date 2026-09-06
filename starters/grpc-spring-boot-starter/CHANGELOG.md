# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [2.0.0] - 2026-09-06

### Added
- Initial release for Spring Boot 4 / Java 25
- MdcPropagatingServerInterceptor for gRPC server-side correlation-id propagation
- Reads `x-request-id` metadata from gRPC requests and puts it in MDC
- Automatic MDC context restoration on RPC completion or cancellation
- GrpcPlatformProperties for configuration
- ApplicationContextRunner tests for Spring Boot autoconfiguration

### Changed
- (First release)

### Fixed
- (No fixes)

### Removed
- (No removals)
