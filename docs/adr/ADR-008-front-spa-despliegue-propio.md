# ADR-008: Front SPA con despliegue propio (opcion spa-standalone)

- Estado: aceptada (2026-12-09), validada en el lab 1 (eshop) — ver SDD-011

## Contexto
La opcion `spa` del archetype empaqueta Angular dentro del jar: front y API se despliegan, escalan y versionan juntos. Para clientes como el banco el front suele tener otro ciclo, otro equipo y otro hosting.

## Decision
Opcion `spa-standalone`: el front vive en `frontend/` y se despliega solo (Static Site / CDN / bucket); la API queda stateless y sin paginas. Las dos opciones conviven: `spa` sigue siendo el camino simple de un solo artefacto.

## Alternativas descartadas
- Mantener solo `spa` (jar unico): acopla el ciclo de vida del front al de la API.
- Server-side rendering (Thymeleaf/htmx, como el lab 1 original): la presentacion queda pegada al backend y no sirve a otros clientes.

## Consecuencias
- Tres capas reales y reemplazables. Hay que operar dos despliegues y resolver como se comunican (ADR-009).
- La opcion no se puede combinar con `spa` en el mismo servicio.
