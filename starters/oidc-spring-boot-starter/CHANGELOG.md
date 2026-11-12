# Changelog

## [2.0.0] - 2026-11-12

### Added
- Starter inicial OIDC estandar (SDD-004, seccion 12) con Boot 4.1.2 / Java 25: conversion de roles del token a authorities
  (`ClaimRolesConverter`, `OidcJwtAuthenticationConverter`) con defaults de Keycloak.
- Activacion solo con `app.infra.security.mode=oidc`.
