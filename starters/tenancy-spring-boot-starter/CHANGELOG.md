# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [2.0.0] - 2026-09-06

### Added

- Initial release for Spring Boot 4.x ecosystem
- `TenantContext`: Thread-local holder for tenant identification
- `TenantResolvingFilter`: Servlet filter that extracts tenant ID from HTTP header
- `TenancyProperties`: Configuration properties with customizable header name and requirement setting
- `TenancyAutoConfiguration`: Auto-configuration for filter registration
- MDC integration: tenant ID automatically added to logs under `tenantId` key
- Support for optional or required tenant headers (configurable via `app.infra.tenancy.required`)
