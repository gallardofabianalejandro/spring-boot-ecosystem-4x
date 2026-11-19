# SDD-007 - Pantalla de Items en el front Angular (`spa`) (2026-11-19)

Estado: IMPLEMENTADO (2026-11-19). Continua SDD-004 (spa) y SDD-005 (CRUD de ejemplo).

## 1. Objetivo
El dashboard del front solo mostraba usuario y roles; con `spa` no habia forma de probar el CRUD de ejemplo (`/api/v1/sample-items`) desde una pantalla. Se agrega una pantalla de Items para listar, crear, editar y borrar.

## 2. Alcance
- Dentro: `ItemService` (HttpClient), pagina `items` con tabla paginada, formulario de alta y edicion, borrado con confirmacion de dos pasos, mensajes de error por codigo HTTP; ruta `/items` con `authGuard`; enlace en la barra y en el dashboard; pruebas Vitest.
- Fuera: busqueda y filtros, ordenamiento, roles por pantalla, ABM de entidades generadas con `NewEntity` (cada una necesitaria su propia pagina).

## 3. Decisiones
- **El front solo llama a `/api/v1/sample-items` con rutas relativas;** el token lo agrega el interceptor existente. Sirve igual con `jwt-auth` y con `oidc-auth` (la variante OIDC superpone solo `AuthService` e interceptores).
- **Sin `window.confirm`:** el borrado pide una segunda confirmacion en la misma fila, asi se prueba sin dialogos del navegador.
- **Errores segun el codigo:** 409 nombre repetido, 400/422 datos invalidos, 404 item inexistente, otros mensaje generico.
- **La pagina vive aunque no haya `persistence`:** el CRUD usa el adaptador en memoria; el front no distingue.

## 4. Criterios de aceptacion
| Criterio | Verificacion |
|---|---|
| `ItemService` arma las URLs y los cuerpos correctos | pruebas Vitest |
| La pagina lista, crea, edita y borra, y muestra el mensaje de cada error | pruebas Vitest |
| `/items` exige sesion | `authGuard` en la ruta |
| Un servicio generado con `spa` muestra y opera items contra la API real | app corriendo + pedidos reales |
| `mvn verify` del servicio con `spa` en verde (incluye los tests del front) | servicio generado |

## 5. Resultado (2026-11-19)
- `ItemService`, modelo `item.model.ts`, pagina `items` (tabla paginada de 10, alta, edicion, borrado con confirmacion en la fila, mensajes por 409/400/422/404/otros), ruta `/items` con `authGuard` y enlace en la barra, tanto en el front de login propio como en la variante OIDC.
- **Pruebas del front:** 57 en verde (10 archivos), 16 nuevas entre `ItemService` y la pagina. Escritas junto con el codigo; no se corrio una vez en rojo antes.
- **Servicio generado con `jwt-auth` + `spa`:** `mvn verify` en verde, 94 pruebas del backend y 57 del front; el bundle trae el codigo de `sample-items`.
- **No verificado:** la pantalla en un navegador real (la logica esta cubierta por Vitest, no la apariencia), y la variante OIDC generada y corrida.
- El dashboard no cambio; se llega a Items desde la barra de navegacion.
