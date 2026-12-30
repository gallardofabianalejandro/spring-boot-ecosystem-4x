# SDD-019: base de datos en Neon como opcion del archetype

**Problema.** El `render.yaml` generado crea una base gratis de Render: una sola por cuenta y vence a los 30 dias.

**Decision.** Opcion `db-neon` (requiere `persistence`). No es un starter: sigue siendo PostgreSQL.
- `render.yaml` sin `databases`; las credenciales se cargan en el panel.
- En `production`, Flyway usa `DB_MIGRATION_URL` (directa) y el pool no deja conexiones ociosas.
- `task neon_env` arma las variables JDBC desde el CLI de Neon.

**Fuera de alcance.** Neon Data API, ramas por PR, migrar servicios ya desplegados.

**Aceptacion.** Con `db-neon` el servicio generado pasa `mvn verify` y su `render.yaml` no declara base; sin `persistence` la generacion falla con un mensaje claro; sin la opcion no cambia nada.
