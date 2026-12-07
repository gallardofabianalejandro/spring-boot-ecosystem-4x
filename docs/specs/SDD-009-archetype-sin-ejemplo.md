# SDD-009 - Archetype sin el ejemplo SampleItem (flag `includeSample`) (2026-12-07)

Estado: APROBADO para implementar (2026-12-07). Confirmado por el usuario: el flag se llama `includeSample` y se ofrece en el template del archetype para elegir si el servicio nace con un CRUD de ejemplo o no. El resto de las preguntas abiertas (seccion 12) sigue con la recomendacion del documento y puede modificarse durante la implementacion. Continua SDD-005 (CRUD de ejemplo y generador), SDD-007 (pantalla Items) y SDD-008 (e2e).

## 0. Aclaraciones
No hubo grilling con el usuario: el pedido ("opcion para generar sin SampleItem") esta acotado y los hallazgos vienen verificados. Lo que sigue sin resolver esta en la seccion 10 (Preguntas abiertas), cada una con recomendacion. El SDD queda en DRAFT hasta resolverlas.

## 1. Objetivo
Hoy todo servicio generado trae el CRUD `SampleItem` (~40 archivos) y no hay forma de quitarlo entero: `archetype-post-generate.groovy` (lineas 131-153) solo borra piezas segun capacidades (adaptador en memoria vs JPA, e2e de ejemplo con login). Quien arranca un servicio real debe borrar a mano controller, handler, casos de uso, puertos, repositorios, tests, `api.http`, el front de items, etc. Se agrega una opcion para generar el servicio **sin** el ejemplo, dejando el esqueleto que compila y pasa `mvn verify`, listo para crear la primera entidad real con `task new_entity` (SDD-005).

## 2. Alcance
- Dentro:
  - Propiedad del archetype `includeSample` (`true` por defecto, `false` para omitir el ejemplo).
  - Lista unica de rutas del ejemplo en el groovy, borrada con `removePath`.
  - Ajuste de los archivos que mezclan ejemplo y plataforma (tests de seguridad, `WebController`, dashboard, front, e2e, `api.http`, README/CLAUDE.md generados).
  - Pruebas en `tools/smoke_archetype.py`, bump de version y CHANGELOG.
- Fuera:
  - Capacidad nueva en `catalog.json` (decision: es una propiedad del archetype, no un modulo del ecosistema).
  - Cambios en `Scaffold.java` / `NewEntity.java` ni en su contrato (SDD-005). `new_entity` genera solo REST; que genere tambien el componente visual es otro SDD.
  - Quitar el ejemplo de un servicio ya generado (no hay migracion hacia atras; para eso esta `git rm`).
  - Cambiar el ejemplo mismo (campos, validaciones).

## 3. Decisiones
- **Un solo flag, `includeSample`, no una capacidad.** Se declara en `archetype-metadata.xml` como `requiredProperty` con `defaultValue` `true` (generar sin pasarlo = comportamiento actual, compatible hacia atras). Se lee en el groovy con `request.properties.get("includeSample")` y en los archivos filtrados por Velocity como `$includeSample`. Ni `catalog.json` ni `Scaffold.java` lo conocen.
- **Lista unica de rutas del ejemplo** (`sampleRoutes`) definida una vez al tope de la seccion del CRUD en el groovy y borrada con el `removePath` existente. El resto de las condiciones del groovy (las que ya borran por capacidad) no se tocan; las rutas ya inexistentes se ignoran (`removePath` sobre un archivo ausente no falla).
- **Dos mecanismos segun el tipo de archivo, ambos ya usados en el archetype:**
  1. Archivos que son *solo* ejemplo: se borran por ruta con `removePath`.
  2. Archivos que *mezclan* ejemplo y plataforma:
     - los filtrados por Velocity (tests Java, README, CLAUDE.md): `#if( $includeSample == "true" ) ... #end`, igual que `WebControllerTest.java` ya hace con `$webDb`;
     - los NO filtrados (frontend, e2e, `http/`, plantillas HTML de `templates/`): marcadores de bloque `sample:begin` / `sample:end` en comentarios del propio lenguaje y el groovy borra lo que hay entre marcadores. Precedente: el reemplazo de texto de `api.http` con jwt-auth. El groovy **falla ruidosamente** (`IllegalStateException`) si un archivo esperado no tiene los marcadores, para que un cambio futuro en el molde no deje el flag silenciosamente roto; el smoke lo atrapa.
- **Los tests de plataforma se conservan, solo pierden las partes del ejemplo.** `AuthApiTest`, `OidcApiTest`, `AuthSwitchTest` y `WebControllerTest` protegen seguridad (login, refresh, CSRF, interruptor `app.auth.enabled`); no se borran. Hoy usan `SampleItemController` como "ruta protegida de ejemplo"; con `includeSample=false` se sacan del `@WebMvcTest(controllers=...)` el controller y los `@MockitoBean` de los 5 use cases, y se omiten los tests `sampleItems_*` / `create_*`. La protecccion de rutas queda cubierta por los tests de `/api/auth/me` (ya existentes en `AuthApiTest`).
- **Sin ejemplo, el modulo `sampleitem` no existe.** Con `modules`, `moduleOf` del groovy manda `WebController*` a `sampleitem`; con el flag en false pasa a `shared` (o `identity`), porque ya no depende de ningun use case del ejemplo. Ver pregunta 4.
- **`includeSample=false` no cambia capacidades.** `core,errors,persistence,spa,...` se resuelven igual; solo cambia que el ejemplo no se emite.

## 4. Que se borra (con `includeSample=false`)
Agrupado por zona; la lista exacta vive en una unica constante del groovy.

| Zona | Rutas (relativas a `src/...` salvo indicacion) |
|---|---|
| Dominio | `domain/model/SampleItem`, `SampleItemData`; `domain/exception/SampleItemNotFoundException`, `SampleItemAlreadyExistsException`; `domain/port/in/{Create,Get,List,Update,Delete}SampleItem(s)UseCase`; `domain/port/out/SampleItemRepository` |
| Aplicacion | `application/usecase/SampleItemUseCaseImpl`; `application/dto/SampleItemDto` |
| API | `api/rest/SampleItemController`, `SampleItemExceptionHandler`; `api/request/SampleItemRequest`; `api/response/SampleItemResponse` |
| Infraestructura | `InMemorySampleItemRepository`, `SampleItemEntity`, `SampleItemJpaRepository`, `JpaSampleItemRepositoryAdapter` |
| Recursos | `main/resources/db/migration/V2__create_sample_item.sql`, `db/seed/R__seed_sample_item.sql`; `test/resources/cleanup-sample-item.sql` |
| Tests | `SampleItemTest`, `SampleItemUseCaseImplTest`, `SampleItemControllerTest`, `InMemorySampleItemRepositoryTest`, `SampleItemRepositoryIntegrationTest`, `SampleItemJpaRepositoryTest`, `SampleItemApiEndToEndTest`, `LocalSeedIntegrationTest` |
| Front (`spa`) | `frontend/src/app/pages/items/` (items.ts, .html, .spec.ts), `services/item.service.ts` y `.spec.ts`, `models/item.model.ts` |
| e2e | `e2e/tests/items.spec.ts` (ver pregunta 2 para el resto de `e2e`) |
| Otros | `http/api.http` (se reduce a salud y OpenAPI), seccion del ejemplo en README/CLAUDE.md generados |

Se editan (no se borran), quitando solo lo del ejemplo:
- Java: `WebController` (el `POST /dashboard/items` y el `CreateSampleItemUseCase`), `AuthApiTest`, `OidcApiTest`, `AuthSwitchTest`, `WebControllerTest`. Cualquier otro test que referencie `SampleItem` se detecta en la fase de verificacion (el smoke falla a compilar si queda uno).
- Plantillas: `templates/dashboard.html` (formulario y fragmento `created`).
- Front: `app.routes.ts` (ruta `/items`), `navbar.html` (enlace), `dashboard.html`/`home.html` si enlazan a Items, `app.routes.spec.ts`, `navbar.spec.ts`, `dashboard.spec.ts` si cuentan el enlace.
- e2e: `support.ts` (`sampleItems`, ruta `**/api/v1/sample-items*`) y los specs que lo usan.
- Directorio de base de datos: con `persistence` pero sin jwt-auth/web-ui-users ni ejemplo, `db/migration` queda vacio (ver riesgo R1).

## 5. Esqueleto minimo que queda
- Clase `Application`, configuracion (`application*.yml`), manejo de errores (ProblemDetail), actuator/health, OpenAPI y observabilidad segun capacidades.
- Segun capacidades elegidas: login (jwt-auth/oidc-auth/web-ui) y su infraestructura, `V1__create_app_user.sql`, `V3__create_event_publication.sql`, front con login, dashboard y pantallas de error.
- Tests de plataforma: seguridad (Auth/Oidc/AuthSwitch), `ModularityTest`/`ModuleTablesTest` con `modules`, arranque del contexto, `SpaRoutingTest`/`SpaServingIntegrationTest` con `spa`, tests del front (auth, guard, interceptores, navbar, tema).
- Herramientas: `tools/NewEntity.java` (+ `Scaffold.java` con `modules`) para crear la primera entidad. Cuando no hay entidad, la migracion siguiente libre que calcula `NewEntity` debe ser coherente (R2).
- Sin: ningun endpoint `/api/v1/*` de negocio, ninguna tabla de negocio.

## 6. Interaccion con capacidades
| Capacidad | Con `includeSample=false` |
|---|---|
| `persistence` | Sin entidad, adaptador, migracion V2 ni seed. Flyway/JPA deben arrancar sin migraciones de negocio (R1). `V1__create_app_user` sigue si hay jwt-auth o web-ui-users. |
| sin `persistence` | Se borra solo lo que el groovy ya borraba mas el adaptador en memoria. |
| `spa` | Se quita la pantalla Items; queda login/dashboard/errores. Las pruebas Vitest que quedan deben seguir en verde. |
| `web-ui` / `web-ui-users` / `web-ui-hybrid` | `WebController` pierde el alta de item; el dashboard queda solo con el usuario. Pruebas de flujo (WebUsers/WebHybrid) se revisan por referencias al ejemplo. |
| `jwt-auth` / `oidc-auth` | Los tests de seguridad se quedan sin la ruta protegida de ejemplo (ver decisiones). |
| `modules` | Desaparece el modulo `sampleitem`; ver pregunta 4. |
| e2e (`spa`+`jwt-auth`) | Ver pregunta 2. |
| `new-entity-tool` | Sin cambios; es el camino previsto para la primera entidad. |

## 7. Criterios de aceptacion
| # | Criterio | Verificacion |
|---|---|---|
| A1 | Generar sin pasar `includeSample` produce exactamente lo de hoy (incluye todos los archivos del ejemplo) | smoke con las capacidades por defecto: `mvn verify` en verde, y el listado de archivos coincide con el de la version anterior |
| A2 | Con `includeSample=false` no queda ninguna referencia a `SampleItem`, `sample-item`/`sample-items`, `ItemService` ni `/items` en el servicio generado (ni en `src`, `frontend`, `e2e`, `http`, README, CLAUDE.md) | busqueda automatizada en el smoke (falla si encuentra una) |
| A3 | Con `includeSample=false` y las capacidades por defecto del smoke (jwt-auth+spa+persistence+bootui+new-entity-tool), `mvn verify` pasa (backend y front) | `tools/smoke_archetype.py` |
| A4 | Con `includeSample=false`, el esqueleto sigue generando una entidad: `java tools/NewEntity.java Alumno ...` + `mvn verify` pasa | smoke con paso extra de `new_entity` |
| A5 | Los tests de seguridad conservados siguen pasando y cubren login, refresh y ruta protegida sin el ejemplo | parte de A3 |
| A6 | Las combinaciones sin persistence, con web-ui, con oidc-auth y con modules compilan y pasan con el flag en false | matriz de la seccion 8 |
| A7 | Si un archivo con marcadores pierde sus marcadores, la generacion falla con un mensaje que nombra el archivo | prueba del groovy (ver 8) |
| A8 | `includeSample` con un valor distinto de `true`/`false` falla con `IllegalStateException` claro | prueba del groovy |

## 8. Plan de pruebas
Todo cambio al archetype exige prueba en `tools/smoke_archetype.py`. Hoy el smoke genera una sola combinacion con `mvn verify`; se extiende asi:
1. `smoke_archetype.py` acepta `--include-sample {true,false}` (por defecto `true`) y lo pasa como `-DincludeSample=...` a `generate_cmd`. Se agregan pruebas unitarias del script (ya es Python) que verifican que `generate_cmd` incluye el flag.
2. Nuevo paso de verificacion tras generar con `false`: recorrer el arbol generado y fallar si aparece alguno de los patrones de A2 (excepto en `target/`, `node_modules/`).
3. Nuevo paso opcional `--then-new-entity`: correr `java tools/NewEntity.java ...` sobre el servicio sin ejemplo y repetir `mvn verify` (A4).
4. Matriz minima a correr antes de mergear (cada una `mvn verify` en verde, con y sin flag donde se indica):

| Combinacion | `true` | `false` |
|---|---|---|
| defecto del smoke (jwt-auth+spa+persistence+bootui+new-entity-tool) | si | si |
| core,errors (sin persistence ni login) | si | si |
| web-ui + persistence | no | si |
| web-ui-users + persistence | no | si |
| oidc-auth + spa | no | si |
| modules + persistence + jwt-auth | no | si |

5. Pruebas del groovy: como hoy no tiene tests propios, A7 y A8 se cubren con una generacion negativa en el smoke (marcador removido del molde en una copia temporal → generar → debe fallar), o con un test de script si ya existe uno. Si no existe infraestructura para eso, queda como limitacion declarada (ver 9).
6. Verificacion que el flag en `true` no cambio nada: comparar el listado de archivos generados antes/despues (A1).

## 9. Entregables y slices
Un SDD = un caso de uso; aunque toca mas de 5 archivos en total, se parte en slices verticales, cada una verificable sola (de mayor a menor incertidumbre).

| # | Slice | Criterios | Verificacion | Checkpoint |
|---|---|---|---|---|
| 1 | Backend sin front: propiedad `includeSample`, lista unica, borrado de rutas, `#if` en los 4 tests de seguridad, `WebController` y README/CLAUDE.md. Generar `core,errors,persistence` y `jwt-auth+persistence` | A1, A2 (back), A5, A8 | `python tools/smoke_archetype.py --include-sample false --capabilities core,errors,persistence` | si: confirmar la lista de rutas |
| 2 | `web-ui` / `web-ui-users` / `web-ui-hybrid` / oidc / modules | A6 | matriz de la seccion 8 (filas web y modules) | no |
| 3 | `spa` + e2e + `http/api.http`: marcadores y bloques en los archivos no filtrados | A2 (front/e2e/http), A3, A7 | smoke por defecto con `false` | si: decidir pregunta 2 |
| 4 | Smoke: flag, busqueda de residuos, paso `new_entity` | A4 | `python tools/smoke_archetype.py --include-sample false --then-new-entity` | no |
| 5 | Version, CHANGELOG, docs | - | revision | no |

Version: hoy 2.5.1; funcionalidad nueva compatible → **2.6.0** (minor). El bump y el CHANGELOG van en la slice 5, en todos los archivos que hoy fijan la version (la skill/automatismo de bump existente los conoce).

## 10. Riesgos conocidos
- **R1 - Flyway sin migraciones:** con `persistence`, sin jwt-auth ni web-ui-users, sin ejemplo y sin `modules`, `db/migration` queda sin archivos y el perfil `local` apunta a `classpath:db/seed` que tampoco existe. Flyway lo trata como advertencia por defecto, pero no esta verificado con la config actual (`validate-on-migrate`, `ignore-migration-patterns`). Mitigacion: probar la fila `core,errors,persistence` con `false` en la slice 1; si falla, dejar un `.gitkeep` o ajustar `locations`.
- **R2 - `NewEntity` y la version de migracion:** con `V2` borrada, la "siguiente libre" puede dar V2 o V1 segun lo que quede. Verificar que no choca con `V1__create_app_user` ni `V3__create_event_publication` (hueco en la numeracion es valido para Flyway, pero confirmar con A4).
- **R3 - Marcadores en archivos no filtrados:** son una convencion nueva en el molde; un editor puede borrarlos sin querer. Se mitiga con el fallo ruidoso del groovy (A7).
- **R4 - Referencias ocultas al ejemplo:** el relevamiento no fue exhaustivo (por ejemplo flujos WebUsers/WebHybrid, `ModuleTablesTest`, `app.routes.spec.ts`, specs e2e de layout/a11y/ui, `application-*.yml`). El criterio A2 las detecta; la lista de la seccion 4 se completa durante la slice 1 y 3.
- **R5 - Sin tests propios del groovy:** su logica se valida generando servicios (limitacion ya conocida desde SDD-005).

## 11. Resiliencia a reinicios
No aplica: es una herramienta de generacion, sin estado ni proceso largo. La generacion es determinista (mismos parametros, mismo resultado) y se puede repetir sin efectos laterales.

## 12. Preguntas abiertas (con recomendacion)
1. **Nombre y semantica del flag.** `includeSample=true|false` (el nombre de la propiedad Maven) o invertido `noSample`. Recomendado: `includeSample`, por defecto `true`; negativos dobles se leen mal.
2. **e2e (Playwright) sin ejemplo.** Casi todos los specs dependen del front de Items (`support.ts`, `signInWithoutBackend(items)`, `items.spec.ts`). Opciones: (a) con `spa+jwt-auth+includeSample=false` borrar todo `e2e` y `e2e.yml`; (b) reescribir `support.ts` y los specs para no depender de Items. Recomendado: **(a) en esta version**, porque (b) es una reescritura de SDD-008 y el valor del ejemplo en e2e es justamente el CRUD; dejar anotado que un servicio real escribe sus propios e2e. Confirmar.
3. **Marcadores vs reescribir archivos.** Para los archivos no filtrados (front, e2e, http, plantillas HTML) se propone marcadores `sample:begin/end` mas borrado por bloque. Alternativa: tener dos versiones de cada archivo (una "sin ejemplo") y copiar la que corresponda, mas simple de entender pero duplica contenido y se desincroniza. Recomendado: marcadores.
4. **Donde cae `WebController` con `modules`.** Hoy va a `sampleitem`. Sin ejemplo: `shared` (abierto) o `identity`. Recomendado: `shared`, ya que sirve paginas y no tiene dominio propio.
5. **Dashboard web-ui sin ejemplo.** Queda solo el nombre del usuario, sin ningun elemento interactivo. Aceptable, o se deja un texto con puntero a `task new_entity`. Recomendado: texto corto con el puntero (una linea).
6. **Interactividad con `archetype:generate`.** `requiredProperty` con default hace que el modo interactivo pregunte `includeSample`; confirmar que esta bien (los demas ya preguntan) y documentarlo en el README del archetype y del ecosistema.
7. **Componente visual de `new_entity` (pedido original del usuario).** Fuera de este SDD; si se quiere, es un SDD aparte (generacion de la pantalla o maqueta por framework en una carpeta de maquetas). Este SDD deja el terreno despejado: sin ejemplo, no hay pantalla de referencia en el front. Confirmar que se especifica despues y en que orden.
