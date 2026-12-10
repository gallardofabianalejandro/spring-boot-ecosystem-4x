# SDD-010 - De maquetas a pantallas: carpeta `maquetas/<front>` y `new_entity --ui` (2026-12-07)

Estado: APROBADO para implementar solo la fase 1 (2026-12-07). Confirmado por el usuario: la carpeta `maquetas/<front>/` propuesta es correcta ("cualquier cosa la modificamos"). Las preguntas abiertas siguen con la recomendacion del documento. Rev. 2 con la aclaracion del usuario. Continua SDD-005 (generador de entidades), SDD-002 (web-ui), SDD-006 (modos de auth), SDD-004 y SDD-007 (spa Angular). Fase 1 implementada en 2.7.0 (2026-12-08), con la ampliacion de la seccion 12; las fases 2 y 3 siguen sin implementar.

## 1. Objetivo
Al crear un CRUD con `new_entity`, que se pueda generar tambien su pantalla funcional en el front que use el servicio, tomando como plantilla una maqueta base que vive en una carpeta organizada por front.

Idea del usuario (textual): "si hacemos un crud estaria bueno que tambien genere su componente visual, o que tengamos la posibilidad de que se genere en alguna opcion de front (Thymeleaf, pero podria ser Angular, React, etc.)". Aclaracion: "tener maquetas para un lenguaje como thymeleaf, angular o react, entonces al momento de crear un crud se tienen que validar en dicha carpeta dichas maquetas para hacerlas pantallas funcionales".

## 2. Interpretacion adoptada
- Hay una carpeta `maquetas/` **organizada por front**: `maquetas/thymeleaf/`, `maquetas/angular/`, `maquetas/react/`. Cada subcarpeta trae las maquetas base de las pantallas de un CRUD: **listar, crear/editar (formulario) y detalle**. No es un descriptor por entidad.
- `new_entity --ui=<front>` **valida** que `maquetas/<front>/` exista y tenga las maquetas requeridas; si falta algo aborta sin escribir y explica que falta. Si pasa, **toma las maquetas como plantilla** y genera las pantallas funcionales de la entidad (campos, validacion, conexion al REST o al controller web).
- "Imagenes" (pregunta abierta 1 de la rev. 1) queda resuelta: no son capturas ni assets; son las propias pantallas generadas a partir de la maqueta. Capturas PNG para regresion visual, si algun dia se piden, son una extension de SDD-008, fuera de este SDD.

## 3. Situacion actual (verificada)
- `NewEntity.java` (SDD-005) genera solo REST: dominio, puertos, caso de uso, DTO, request/response, controller, handler 404, persistencia y 4 pruebas. Ninguna pantalla.
- La unica pantalla de CRUD es la de `SampleItem`: Thymeleaf+HTMX en `api/web` (`WebController`, SDD-002) y pagina `items` en Angular (SDD-007, que deja fuera "ABM de entidades generadas con `NewEntity`").
- `web-ui` y `spa` son excluyentes (SDD-006): un servicio tiene como maximo un front.
- Existe el archetype `spa` (Angular 22). **No existe archetype de React.**
- `SampleItem` puede no estar presente (tema de SDD-009): el generador de pantallas no debe depender de el.
- No existe la carpeta `maquetas/` ni formato definido.

## 4. Decisiones de diseno

### 4.1 Formato de maqueta: plantilla con placeholders, por front
Cada maqueta es un **archivo del propio lenguaje del front con placeholders**, no un formato neutro:
| Formato | Veredicto |
|---|---|
| **Plantilla nativa del front con placeholders** (`list.html`, `form.html`, `detail.html` para Thymeleaf; `.ts`/`.html` para Angular; `.tsx` para React) | **Recomendado.** Se puede abrir y mirar (las plantillas Thymeleaf se ven como HTML estatico), la edita quien conoce ese front, sin interprete extra. |
| Descriptor YAML por entidad | No como maqueta. Ver 4.4. |
| PNG / draw.io / Excalidraw | Solo referencia humana al lado de la maqueta; el generador no los lee. |

Placeholders minimos (a fijar en la implementacion, deliberadamente pocos): `{{Entity}}`, `{{entity}}`, `{{entities}}`, `{{path}}` y un bloque repetible por campo, por ejemplo `<!--@fields--> ... <!--@/fields-->` con `{{field.name}}`, `{{field.label}}`, `{{field.input}}` (control segun tipo), `{{field.required}}`. Sin logica en la plantilla: reemplazo de texto y repeticion, nada mas.

### 4.2 Ubicacion: el molde la entrega, el servicio la posee
- **El archetype copia `maquetas/<front>/` al servicio generado**, solo el front que corresponde a sus capacidades (`web-ui` -> `thymeleaf`; `spa` -> `angular`). El servicio queda duenio de su copia: puede editarla para que todas sus pantallas nuevas salgan con su estilo.
- Razon: si estuviera solo en el molde, `NewEntity.java` (que viaja dentro del servicio) no la podria validar ni el equipo ajustarla; si estuviera solo en el servicio sin que el molde la entregue, habria que escribirla desde cero.
- Una maqueta nueva (otro front, otro estilo) se agrega como subcarpeta; se valida por nombre.

### 4.3 Validacion
Antes de escribir nada, `new_entity --ui=<front>`:
1. El front pedido es uno declarado (`thymeleaf`, `angular`, `react`); si no, aborta.
2. La capacidad del servicio lo admite (`thymeleaf` exige `web-ui`; `angular` exige `spa`; `react` no tiene archetype y aborta indicando que no esta disponible).
3. `maquetas/<front>/` existe y contiene las tres maquetas requeridas (listar, formulario, detalle).
4. Cada maqueta contiene los placeholders obligatorios (al menos `{{Entity}}` y el bloque de campos en lista y formulario) y no contiene placeholders desconocidos.
5. Ningun archivo de destino existe (regla SDD-005: nunca pisa).
Si algo falla: no escribe nada y dice cual es el problema y como corregirlo.

### 4.4 Descriptor YAML por entidad: no hace falta ahora
Los campos, tipos y opcionalidad ya vienen de los atributos de `new_entity`. Lo unico que el YAML aportaria es **etiquetas, orden de columnas y ayuda por campo**. Recomendacion: no crearlo; las etiquetas salen del nombre del campo. Disparador para sumarlo (como archivo opcional `maquetas/<front>/<entidad>.yaml`, solo para esos tres datos): un pedido real de etiquetas o columnas distintas de lo derivado.

### 4.5 Reglas comunes
- **No toca objetos de dominio ni de application existentes**; solo agrega archivos nuevos.
- **Las pantallas no usan el modelo de dominio**: DTOs de vista (`{Entidad}View`, `{Entidad}Form`) en `api/web` para Thymeleaf.
- **Tipos** de SDD-005 con su control (`text`, `number`, `checkbox`, `date`, `datetime-local`, UUID como texto); opcionales sin `required`.
- **Seguridad:** pruebas con `@WithMockUser` y `csrf()`.
- **Sin flag `--ui`**, la salida es identica a hoy.

## 5. Fases y disparadores
| Fase | Que | Disparador |
|---|---|---|
| 1 | `--ui=thymeleaf` con `maquetas/thymeleaf` entregada por el archetype con `web-ui`, mas regla ArchUnit | Aprobacion de este SDD y una entidad generada que hoy se opere solo por API. Es el unico front con consumidor y archetype listo. |
| 2 | `--ui=angular` sobre el archetype `spa` existente (`maquetas/angular`, servicio HttpClient, modelo, pagina, ruta con `authGuard`, pruebas Vitest) | Un servicio con `spa` que necesite pantalla de una entidad generada. |
| 3 | React | **Declarado, no implementado.** Disparador: un consumidor concreto y la existencia de un archetype React. Hasta entonces `--ui=react` aborta con "no disponible" y no se entrega `maquetas/react`. |

### 5.1 Fase 1 en detalle
- Dentro: archivos nuevos por entidad: `{Entidad}View`, `{Entidad}Form`, `{Entidad}WebController` (listar paginado, alta, edicion, detalle, borrado; sin logica de negocio, solo puertos in; fragmentos HTMX como `WebController` de `SampleItem`), plantillas en `templates/{entidad}/` derivadas de las maquetas, fragmento de navegacion, pruebas `@WebMvcTest` (lista, alta valida, alta invalida con errores por campo, detalle, borrado, requiere sesion).
- Fuera: relaciones, filtros, ordenamiento por columna, roles por pantalla, subida de archivos.
- **Regla ArchUnit opcional:** en la `ArchitectureTest` del molde, solo con `web-ui`: las clases de `api.web` no dependen de `domain.model`. Prueba negativa en `tools/smoke_archetype.py`. Riesgo: el `WebController` de `SampleItem` puede romperla hoy (pregunta 6).
- **Proceso del archetype:** pruebas en `tools/smoke_archetype.py` (servicio con `web-ui` + `--ui=thymeleaf`: `mvn verify` verde; sin `web-ui`: aborta limpio; carpeta `maquetas/thymeleaf` borrada o con maqueta faltante: aborta limpio), bump minor (hoy 2.5.1) y CHANGELOG.
- Archivos tocados estimados: `NewEntity.java` (y quiza `tools/NewEntityUi.java` si crece), `maquetas/thymeleaf/*` en el molde, plantilla de `ArchitectureTest`, post-generate (copiar maquetas segun capacidad), smoke, CHANGELOG, version, README.

## 6. Relacion con otros SDD
| SDD | Relacion |
|---|---|
| 002 | Fase 1 reutiliza Thymeleaf, HTMX, Pico y `api/web`. |
| 004 / 007 | Fase 2 extiende el archetype `spa`; el "fuera de alcance" de SDD-007 es esta fase. |
| 005 | Se extiende `NewEntity.java` respetando sus reglas. |
| 006 | Los tres modos de `web-ui` reciben la pantalla por igual. |
| 009 | Ortogonal: el generador no asume que `SampleItem` existe. |

## 7. Criterios de aceptacion (fase 1)
| Criterio | Verificacion |
|---|---|
| Sin `--ui`, salida identica a hoy | smoke: diff de arboles |
| Servicio con `web-ui` trae `maquetas/thymeleaf` con listar, formulario y detalle; sin `web-ui` no la trae | smoke |
| `--ui=thymeleaf` sin `web-ui` aborta sin escribir y nombra la capacidad | smoke |
| `maquetas/thymeleaf` ausente, con maqueta faltante o con placeholder desconocido: aborta sin escribir y explica | smoke |
| `--ui=react` y `--ui=angular` sin su capacidad abortan con mensaje claro | smoke |
| Con `web-ui` (modos A, B, C) la entidad trae controller de vista, DTOs, plantillas y pruebas, y `mvn verify` pasa | servicio generado por modo |
| Editar la maqueta del servicio cambia la pantalla generada (prueba con un marcador) | smoke |
| Alta invalida muestra errores por campo; sin sesion redirige a login | `@WebMvcTest` generados |
| Los 8 tipos y opcionales dan el control correcto | entidad de 8 tipos |
| `ArchitectureTest` falla si `api.web` importa `domain.model` | smoke (negativa) |
| Si algun destino existe, aborta | smoke |
| Version subida y CHANGELOG | revision |
| Pantalla en navegador real | manual (informar si no se hizo, como SDD-007) |

## 8. Resiliencia e idempotencia
Es generacion de archivos, sin estado ni procesos. Idempotencia: valida todo primero y aborta sin escribir si algo falla o algun destino existe; re-ejecutar tras un fallo no deja mezcla.

## 9. Preguntas abiertas (con recomendacion)
1. **Quien disena y mantiene las maquetas base?** Recomendacion: las entrega el molde (mantenidas con el archetype) y cada servicio las adapta; un cambio de estilo global se hace en la copia del servicio.
2. **Como se versionan?** Recomendacion: van versionadas con el archetype; un `README` o comentario de cabecera en la carpeta indica con que version del molde se entrego. Al actualizar el molde, las copias de servicios existentes no se tocan solas.
3. **Conjunto exacto de maquetas requeridas** (el detalle, obligatorio u opcional?). Recomendacion: las tres obligatorias, para que "validar" sea simple.
4. **Navegacion:** como enlazar la pantalla nueva sin editar el layout (rompe "nunca pisa"). Recomendacion: fragmento `nav-entidades` nuevo, incluido por el layout en un hueco que el molde deja (cambio chico en fase 1).
5. **Rutas de pantalla** frente al path REST. Recomendacion: path REST sin el prefijo `/api/v1`, para no chocar con las cadenas por ruta del modo C.
6. **La regla ArchUnit rompe hoy `WebController` de `SampleItem`?** No se verifico. Recomendacion: verificar al empezar; si rompe, corregir `SampleItem` con DTOs de vista en el mismo cambio, sin excepcion permanente.
7. **Sintaxis exacta de placeholders y bloque repetible.** Recomendacion: fijarla en la implementacion con el minimo de tokens y revisarla con el usuario antes de aprobar.
8. **Angular: maqueta como componente standalone unico o varios archivos?** Se define al llegar el disparador de la fase 2.

## 10. Limitaciones previstas
- Sin verificacion visual automatica: las pruebas cubren logica y estructura.
- Sin relaciones entre entidades ni listas desplegables de otra entidad.
- Cada version mayor de Thymeleaf/HTMX/Pico (o Angular en fase 2) obliga a revisar las maquetas.

## 11. Agentes a invocar
- `simplicity-architect` y `adr-engineer`: revision antes de aprobar (el recorte por fases, la plantilla con placeholders frente a un descriptor, y si la regla `api.web` sin `domain.model` merece ADR).
- `java-testing-engineer` (RED) y `spring-boot-engineer` (GREEN) solo para la fase 1, tras aprobacion.
- `diagram-engineer`: opcional, flujo `new_entity --ui` -> validacion -> archivos.

## 12. Ampliacion (2026-12-08): suite e2e Playwright para `web-ui`
Pedida al implementar la fase 1; no estaba en la rev. 2.
- Todo servicio con `web-ui` trae `e2e/` (aparte de la suite Angular de SDD-008, que no cambia): `acceso.spec.ts` siempre y `ejemplo.spec.ts` solo con `includeSample=true` (el ejemplo solo tiene pantalla de alta en el panel).
- `new_entity --ui=thymeleaf` suma `e2e/tests/{entidad}.spec.ts`. Si el servicio ya no tiene `e2e/tests/support.ts`, avisa y no lo genera.
- `playwright.config.ts` levanta `mvn -q spring-boot:run` con perfil `local` en el puerto 8089. Lee `.platform.json`: sin infraestructura apaga docker compose; con `persistence`, `redis`, `mongo`, `kafka`, `jms` o `mail` lo deja encendido (requiere Docker), salvo que se defina `DB_URL`. Con `BASE_URL` no levanta nada.
- Con `web-ui-users` y `web-ui-hybrid` las pruebas registran su usuario (el registro solo existe en `local`); contra otro ambiente usar `E2E_USER` y `E2E_PASSWORD`.
- No se genera workflow de GitHub para esta suite ni forma parte de `mvn verify`.

## 13. Decisiones tomadas al implementar la fase 1
- Menu: en vez de un fragmento por archivo, cada entidad aporta un bean `NavEntry` que `NavigationAdvice` pone en el modelo; el layout lo recorre en un hueco fijo. Agregar entidades no edita archivos existentes.
- Borrado con HTMX usando `hx-select` sobre la pagina completa: el controller no tiene codigo especifico de fragmentos y funciona sin JavaScript.
- `api.web` no puede usar `domain.model`: el alta pasa por `{Entidad}Request` y el listado por `{Entidad}PageDto` (nuevo, en `application/dto`). El `WebController` del ejemplo se ajusto para cumplir la regla (pregunta 6).
- `NewEntity.java` valida el front y delega en `tools/NewEntityUi.java`, que solo existe con `web-ui`.
- Limites: un `Boolean?` se guarda como `false` si no se marca; las fechas con hora se editan en UTC y con precision de segundos.
