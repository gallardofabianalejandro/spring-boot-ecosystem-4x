# SDD-008 - Pruebas de punta a punta con Playwright para `spa` (2026-11-19)

Estado: IMPLEMENTADO (2026-11-19). Continua SDD-004 (spa) y SDD-007 (Items).

## 1. Objetivo
La pantalla de Items y el flujo de login se verificaban solo con Vitest (logica) y a mano. Se agrega una prueba automatica en navegador real que recorre registro, ingreso y CRUD de items contra una instancia corriendo: local, Render o cualquier URL.

## 2. Alcance
- Dentro: carpeta `e2e/` en el servicio generado con `spa` + `jwt-auth` (Playwright, TypeScript, Chromium), tareas `task e2e_install` y `task e2e`, workflow de GitHub `e2e.yml` que se lanza solo a mano.
- Fuera: la variante `oidc-auth` (el login lo hace un proveedor externo), otros navegadores, pruebas visuales, carga masiva.

## 3. Decisiones
- **Vive en el servicio, no en el repo del ecosistema:** prueba la aplicacion generada.
- **Carpeta `e2e/` con su propio `package.json`**, separada de `frontend/`: `npm ci` del front y `mvn verify` no descargan Playwright ni navegadores.
- **No forma parte de `mvn verify`:** necesita la app corriendo y descarga navegadores (cientos de MB).
- **`BASE_URL` configurable** (por defecto `http://localhost:8080`, donde el backend sirve el front empaquetado). Contra Render funciona porque el Blueprint deja el registro abierto para pruebas.
- **Datos propios por corrida:** usuario `e2e-<timestamp>` e items con nombre unico; el test borra el item que crea. El usuario queda en la base.
- **Selectores por rol y etiqueta** (como los ve una persona), sin ids ni clases CSS.
- **Workflow manual:** `workflow_dispatch` con la URL como entrada; no corre en cada push para no consumir minutos ni depender de una app desplegada.

## 4. Como se dispara
| Contexto | Comando |
|---|---|
| Local (app empaquetada corriendo en 8080) | `task e2e_install` una vez y `task e2e` |
| Contra Render | `BASE_URL=https://<servicio>.onrender.com task e2e` |
| GitHub Actions | pestana Actions, workflow `E2E`, `Run workflow`, con la URL |

## 5. Criterios de aceptacion
| Criterio | Verificacion |
|---|---|
| La prueba recorre registro, login, crear, duplicado, editar y eliminar | corrida real contra un servicio generado |
| `/items` sin sesion redirige a `/login` | corrida real |
| El servicio generado con `spa` + `jwt-auth` trae `e2e/` y el workflow; sin `spa` o con `oidc-auth` no | generacion de variantes |
| `mvn verify` no cambia ni se hace mas lento | `mvn verify` del servicio con `spa` |

## 6. Resultado (2026-11-19)
- Playwright 1.65.1 con Chromium; dos pruebas: `/items` sin sesion redirige a `/login`, y el flujo registro, login, crear, nombre repetido, editar y eliminar.
- **Primera corrida contra un servicio real (jar de `student`, Postgres 16 en contenedor): fallaron las dos.** Una falla era mia (un `\b` dentro de un template literal es un backspace). La otra era un defecto real: abrir o recargar `/items` directo daba **404**, porque `AngularForwardController` no tenia esa ruta (la lista del backend y la del router de Angular estan duplicadas a proposito). Se agrego `/items` al controlador y a `SpaRoutingTest`.
- Tras el arreglo: 2 de 2 en verde en 4,6 s contra la app local; `SpaRoutingTest` en verde.
- Generacion verificada: `spa` + `jwt-auth` trae `e2e/`, el workflow `e2e.yml`, las tareas `e2e_install` y `e2e` y las entradas de `.gitignore`; sin `spa` o con `oidc-auth` no trae nada de eso.
- **No verificado:** correr el workflow en GitHub Actions, y la prueba contra una instancia de Render (el servicio desplegado antes de este arreglo sigue dando 404 al recargar `/items`).
