# SDD-005 - CRUD de ejemplo y generador de entidades (2026-11-13)

## 1. Objetivo
1. El ejemplo `SampleItem` del molde es un CRUD completo y real (crear, listar paginado, consultar, actualizar, borrar) para poder levantar el servicio y ver los datos en una tabla.
2. `tools/NewEntity.java` genera lo mismo para cualquier entidad a partir de su nombre y atributos, en cualquier momento de la vida del servicio.

## 2. Alcance
- Dentro: dominio (record + Data + excepcion), puertos in/out, caso de uso, DTO, request/response, controller REST, handler 404, entidad JPA + adaptador + migracion Flyway (con `persistence`) o adaptador en memoria (sin ella), y 4 pruebas (dominio, caso de uso, controller, repositorio contra PostgreSQL).
- Fuera: relaciones entre entidades, filtros de busqueda, unicidad de campos (solo `SampleItem.name` es unico), borrado logico, seguridad por rol.

## 3. Decisiones
- **Java 25, solo caracteristicas estables:** records con validacion en el constructor compacto, `_` en lambdas y `catch`, `switch` con expresiones, bloques de texto. No se usan funciones en vista previa.
- **Dominio sin dependencias externas:** `Paged<T>` propio en el dominio; el controller lo convierte a `PageResponse` del core starter.
- **Entidad JPA como clase** (exigencia de JPA); el modelo de dominio es un record. La entidad extiende `BaseAuditableEntity`.
- **Generador en un solo archivo Java** que viaja dentro del servicio (`java tools/NewEntity.java`, tambien `task new_entity -- ...`): sin Python ni instalaciones. Lee `basePackage` y `capabilities` de `.platform.json`. Nunca pisa archivos: si alguno existe, aborta sin escribir nada. La version de la migracion es la siguiente libre.
- **Tipos:** String, Integer, Long, BigDecimal (escala 2), Boolean, LocalDate, Instant, UUID; `?` = opcional. Listados ordenados por el primer campo obligatorio.
- **Seguridad en las pruebas:** si el servicio usa web-ui, jwt-auth u oidc-auth, las pruebas del controller llevan `@WithMockUser` y `csrf()`.

## 4. Criterios de aceptacion y resultado
| Criterio | Resultado |
|---|---|
| CRUD de ejemplo verificado con curl contra PostgreSQL (crear, duplicado 409, invalido 422, listar paginado, actualizar, borrar, 404 posterior) y tabla con auditoria | OK |
| Pruebas de 4 combinaciones del molde (en memoria 45, oidc 52, jwt+persistence 80, web+bootui) | OK |
| Generador: 8 tipos y opcionales, compila y pasa; 2 entidades en un servicio (100 pruebas, arquitectura y cobertura) | OK |
| Generador: no pisa archivos, rechaza tipos invalidos | OK |
| Generador sobre servicios sin base (67 pruebas) y con OIDC (74) | OK |
| Prueba real del CRUD generado (`Alumno` con los 8 tipos) contra PostgreSQL | OK |

## 5. Limitaciones conocidas
- El generador no tiene pruebas automaticas propias: se valida generando servicios y corriendo sus pruebas.
- La auditoria registra como autor el nombre de la aplicacion, no el usuario autenticado.
- Pluralizacion del endpoint en espanol simple (`--path=` la reemplaza).

## 6. Addendum 2026-11-13: Flyway por perfil e interruptor del login
- **Flyway:** base con `clean-disabled: true`, `validate-on-migrate: true` e `ignore-migration-patterns: repeatable:missing`. El perfil `local` suma `classpath:db/seed` (datos de ejemplo) y habilita `clean`. El resto de los perfiles no ve `db/seed`.
  Hallazgo: sin `repeatable:missing`, cambiar de `local` a `production` sobre la misma base fallaba la validacion de Flyway (el seed aplicado ya no se resolvia). Solo se ignoran las repetibles faltantes; las versionadas siguen validandose.
- **Login:** `app.auth.enabled` (por defecto true, variable `AUTH_ENABLED`) en jwt-auth, oidc-auth y web-ui. En false no se cargan las cadenas de seguridad ni `AuthController`/`MeController`; `OpenSecurityConfig` deja todo abierto sin CSRF. `AuthDisabledGuard` aborta el arranque con el perfil `production` o `prod`.
- **Verificado:** pruebas del protector (6) y del interruptor (2) y del seed (2); servicios generados: sin login 45, oidc 60, jwt+persistence 90, web-ui+persistence 65. De punta a punta: local con seed y 401 sin token; local con login apagado (200, `/api/auth/login` 404, POST sin CSRF 201); production sobre la misma base arranca; production con login apagado se niega.
- **Limitacion:** con `spa` y el login apagado la pantalla de ingreso del front deja de funcionar (no hay `/api/auth/*`).
