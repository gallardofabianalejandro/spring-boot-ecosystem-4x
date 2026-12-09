# SDD-012 - Opcion `spa-standalone` del archetype y pasos para futuros labs/clientes (2026-12-09)

Estado: APROBADO el 2026-12-09 por el usuario. Se separa de SDD-011 (que define la API v1, el front SPA y el despliegue en Render del lab 1). Esta fase empieza cuando el lab funciona de punta a punta (gate de SDD-011). Objetivo: que el ecosistema genere la misma forma (API desacoplada + SPA con despliegue propio) lista para reutilizar en el banco u otros clientes, con pasos documentados y sin baches de funcionalidad, comportamiento o seguridad.

## 1. Alcance
Dentro: nueva opcion del archetype `spa-standalone`, reglas en `catalog.json` y `tools/capability_rules.py`, generacion de `frontend/` independiente, `openapi/` con test de deriva y validador de contrato, `render.yaml` con Static Site + API + base, `e2e/` con dos URL, README con pasos, CI del front, soporte de las capacidades que el lab descubra que faltan en los starters (ETag/If-Match, idempotencia HTTP, `@Version`, `errors[]`, cookie configurable), pruebas en `tools/smoke_archetype.py`, bump de version y CHANGELOG, DESPLEGAR_EN_RENDER.md con Static Site.
Fuera: React/Vue, OIDC con front separado (variante futura, G17), previews por PR, dominio propio.

## 2. Diseno (de SDD-011 seccion 7)
Se toman tal cual las secciones 7.1 a 7.5 de SDD-011: comparacion con `spa`, nombre `spa-standalone` (D3 cerrada), reglas (`requires`: jwt-auth | oidc-auth, oidc-auth marcado no verificado; `conflictsWith`: spa, web-ui, web-ui-hybrid), contenido generado y pruebas del archetype. Se agrega lo que decidio el usuario: nada se simplifica; lo que descubra el lab se incorpora al template.
Pendientes a cerrar aqui (revision adr-engineer): compatibilidad con la opcion `modules` (ADR-007) y regla ArchUnit `api.rest` sin `domain.model` valida con y sin `modules`.

## 3. Slices
| # | Slice | Criterio de aceptacion | Orden TDD |
|---|---|---|---|
| T1 | Catalogo y reglas | Reglas de compatibilidad con pruebas; combinaciones invalidas rechazadas | RED en `test_capability_rules.py` |
| T2 | Capacidades de starters que el lab confirmo como gap | Cada gap confirmado (G3 a G10, G15, G16) tiene su implementacion en el starter o en el archetype, con pruebas | RED por starter |
| T3 | Archetype: `frontend/`, `openapi/`, `render.yaml`, `e2e/`, CI | Servicio generado: `mvn verify` sin Node, front construye y pasa Vitest, e2e en verde, sin `AngularForwardController` | RED en `smoke_archetype.py` |
| T4 | Documentacion y release | DESPLEGAR_EN_RENDER.md, README generado, ADR-008 a ADR-012, CHANGELOG, bump minor, `catalog.json updatedAt` | -- |

## 4. Criterios de aceptacion
Los del escenario "Template" de SDD-011 s12, mas: un servicio generado con `spa-standalone` se despliega en Render (API + Static Site + base) con los mismos pasos que el lab, y el servicio generado sin la opcion no cambia.


## 5. Estado de implementacion (2026-12-09)
Validado en el lab 1 (`design-microservices-labs`, PR de la rama `feat/api-v1-spa-separado`): API v1, SPA, e2e y despliegue Render como blueprint. Del ecosistema se entrego:
- Hecho: arreglo del starter `persistence` (el `IdempotencyStore` JDBC ahora gana al del core; test RED/GREEN) y ADR-008 a ADR-012.
- Pendiente (slices T1 a T4): opcion `spa-standalone` en `catalog.json` y `capability_rules.py`, generacion de `frontend/`, `openapi/`, `render.yaml` Static Site y e2e desde el archetype, `smoke_archetype`, helpers de ETag/If-Match e Idempotency-Key en los starters, jwt-auth como starter (hoy es codigo generado), cliente TypeScript generado, CHANGELOG y bump minor. El lab es la referencia de lo que el archetype debe generar.
