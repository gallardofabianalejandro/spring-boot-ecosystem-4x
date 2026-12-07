# SDD-010 - De maquetas a pantallas: `new_entity --ui` y carpeta de maquetas (2026-12-07)

Estado: DRAFT. Continua SDD-005 (generador de entidades), SDD-002 (web-ui), SDD-006 (modos de auth), SDD-004 y SDD-007 (spa Angular). Solo especificacion: no hay codigo, ni cambios en `catalog.json` ni en el archetype.

## 1. Objetivo
Que quien genere un CRUD con `new_entity` pueda obtener tambien su pantalla, en el front que use el servicio, y que las maquetas del equipo tengan un lugar fijo del que el generador las tome como insumo.

Idea del usuario (textual): "si hacemos un crud estaria bueno que tambien genere su componente visual, o que tengamos la posibilidad de que se genere en alguna opcion de front (Thymeleaf, pero podria ser Angular, React, etc.); posiblemente tener una carpeta donde dejemos o querramos que se generen las maquetas y de ahi se tomen para generar las imagenes".

## 2. Situacion actual (verificada)
- `NewEntity.java` (SDD-005) genera solo REST: dominio, puertos, caso de uso, DTO, request/response, controller, handler 404, persistencia y 4 pruebas. Ninguna pantalla.
- La unica pantalla de CRUD existe para `SampleItem`: Thymeleaf+HTMX en `api/web` (`WebController`, SDD-002) y pagina `items` en Angular (SDD-007, que deja fuera expresamente "ABM de entidades generadas con `NewEntity`").
- `web-ui` y `spa` son excluyentes (SDD-006): un servicio tiene como maximo un front.
- Un servicio sin `SampleItem` no se puede generar: `archetype-post-generate.groovy:131-153` solo recorta piezas segun capacidades y `Scaffold.java:84` exige `modules`. Esto es el tema de otro SDD (SDD-009); aca solo importa que el CRUD de ejemplo puede o no estar presente, asi que el generador de pantallas no debe depender de el.
- No existe ninguna carpeta de maquetas ni ningun formato definido.

## 3. Evaluacion KISS/YAGNI y consecuencia de diseno
Una evaluacion previa concluyo que un generador de pantallas completo (varios frontends, maquetas, imagenes) con **una sola unidad usuaria** es prematuro. Este SDD lo acepta: se divide en tres fases, cada una con un **disparador** medible. Solo la fase 1 se propone implementar ahora; las fases 2 y 3 quedan especificadas para decidir despues, no comprometidas.

| Fase | Que | Disparador para implementarla |
|---|---|---|
| 1 | `new_entity --ui=thymeleaf` | Aprobacion de este SDD y una entidad generada real que hoy se opere a mano por API |
| 2 | Carpeta `maquetas/` como insumo | Al menos 2 entidades con pantalla pedidas por usuarios distintos, o una maqueta de diseno que alguien deba respetar |
| 3 | `--ui=angular` (y React u otros) | Un servicio con `spa` que ya necesite pantallas de entidades generadas; React solo con un consumidor concreto |

## 4. Fase 1 - `new_entity --ui=thymeleaf`

### 4.1 Alcance
- Dentro: flag opcional `--ui=thymeleaf` en `NewEntity.java` (tambien via `task new_entity -- ... --ui=thymeleaf`). Sin el flag, la salida es identica a hoy.
- El generador valida contra `.platform.json`: `--ui=thymeleaf` exige la capacidad `web-ui` (cualquiera de sus modos A, B o C). Si falta, aborta sin escribir nada con un mensaje que dice que capacidad falta.
- Genera, ademas de lo de SDD-005:
  - **DTOs de vista** (records en `api/web`): `{Entidad}View` (fila/detalle) y `{Entidad}Form` (alta y edicion, con anotaciones de validacion). Se mapean desde y hacia los records de application; la pantalla nunca recibe el modelo de dominio.
  - **`{Entidad}WebController`** en `api/web`: listado paginado, formulario de alta, edicion, borrado; sin logica de negocio, solo llama a los puertos in. Mismo estilo de fragmentos HTMX que `WebController` de `SampleItem`.
  - **Plantillas** `templates/{entidad}/list.html`, `form.html` y fragmento de fila, con Pico CSS (ya viene por webjar) y token CSRF.
  - **Enlace en la barra de navegacion**: ver pregunta abierta 4.
  - **Pruebas**: `@WebMvcTest` del controller (lista, alta valida, alta invalida 422/errores de campo, borrado, requiere sesion). Con TDD: se generan junto al codigo, como las demas.
- Fuera: relaciones entre entidades, filtros, ordenamiento por columna, roles por pantalla, subida de archivos.

### 4.2 Reglas de diseno
- **No toca objetos de dominio ni de application existentes.** Solo agrega archivos nuevos (igual que SDD-005: nunca pisa; si alguno existe, aborta sin escribir). Los DTOs de vista viven en `api/web`.
- **Tipos:** los 8 de SDD-005 con su control HTML (`text`, `number`, `checkbox`, `date`, `datetime-local`, el UUID como texto). Opcionales (`?`) sin `required`.
- **Seguridad:** las pruebas llevan `@WithMockUser` y `csrf()`, igual que el resto.
- **Consistencia con `SampleItem`:** la salida debe ser lo mas parecida posible a lo que ya hace `WebController`, para que haya un solo estilo de pantalla en el molde.

### 4.3 Regla ArchUnit opcional (parte de la fase 1)
Se agrega a la `ArchitectureTest` del molde, **solo cuando `web-ui` esta activa**:
> Las clases de `api.web` no dependen de `domain.model` (pueden usar DTOs de application y DTOs de vista).

- "Opcional" significa: se genera solo con `web-ui`; los servicios sin pantallas no la llevan.
- Riesgo: el `WebController` actual de `SampleItem` puede romper la regla si hoy usa el modelo de dominio. Antes de activarla hay que verificarlo; si lo rompe, la implementacion lo corrige (DTO de vista para `SampleItem`) o la regla nace con la excepcion declarada y un plan de retiro. Ver pregunta 6.
- Pruebas: la regla debe tener una prueba negativa (clase de `api.web` que importa dominio hace fallar la regla) en `tools/smoke_archetype.py`, no solo la positiva.

### 4.4 Cambios de archetype y proceso
Como todo cambio al archetype: pruebas en `tools/smoke_archetype.py` (servicio generado con `web-ui` + `new_entity --ui=thymeleaf`: `mvn verify` en verde; servicio sin `web-ui` + `--ui=thymeleaf`: aborta limpio), bump de version (hoy 2.5.1, minor: capacidad nueva, sin ruptura) y entrada en CHANGELOG. `NewEntity.java` viaja dentro del servicio, de modo que el cambio llega por el archetype.

### 4.5 Archivos estimados
`NewEntity.java` (+ plantillas de texto de las pantallas), plantilla del `ArchitectureTest`, `tools/smoke_archetype.py`, `CHANGELOG.md`, version, README del molde. Si el generador crece mucho, se evalua separar las plantillas de pantalla en un segundo archivo `tools/NewEntityUi.java` (el criterio de un solo archivo de SDD-005 es de comodidad, no de principio).

## 5. Fase 2 - Carpeta de maquetas como insumo

### 5.1 Idea
Una carpeta `maquetas/` en la raiz del servicio generado donde el equipo deja las maquetas de las pantallas. `new_entity --ui=...` las lee si existen para ajustar la pantalla; si no existen, usa el diseno por defecto de la fase 1. La carpeta es **insumo, no salida**: el generador nunca escribe ahi ni la exige.

### 5.2 Formato de maqueta: evaluacion
| Formato | A favor | En contra | Veredicto |
|---|---|---|---|
| **Descriptor YAML** (`maquetas/{entidad}.yaml`) | Legible por maquina y por humanos, versionable, sin herramientas; sirve a cualquier front; revisable en un PR | No es visual; hay que definir su esquema | **Recomendado como unico formato de entrada** |
| HTML estatico | Visual, abre en el navegador | El generador tendria que "entender" HTML arbitrario; acopla a un front | Solo como referencia humana |
| PNG / imagen | Lo que suele entregar diseno | No es interpretable sin vision/IA; no determinista | Solo como referencia humana, nunca como insumo del generador |
| draw.io / Excalidraw | Editables, ya se usa Excalidraw en el repo | Formato XML/JSON verboso; el mapeo a campos es ambiguo | Descartado como insumo; sirve de boceto |

Contenido minimo del descriptor (a confirmar en la implementacion): entidad, titulo de pantalla, lista de columnas visibles con etiqueta y orden, campos del formulario con etiqueta, tipo de control y ayuda, acciones permitidas (crear/editar/borrar). Todo opcional; lo que falte lo completa el generador desde los atributos de la entidad. Una imagen o HTML de referencia puede acompanar con el mismo nombre (`{entidad}.png`) sin que el generador la lea.

### 5.3 Regla
Un descriptor que mencione un campo inexistente en la entidad o un tipo incompatible hace abortar el generador sin escribir nada (consistente con "nunca pisa, aborta sin escribir").

### 5.4 Disparador
Ver seccion 3. Mientras no se cumpla, no se define el esquema YAML: se evita fijar un formato sin una maqueta real que lo ponga a prueba.

## 6. Fase 3 - Otros frontends

- **Angular:** el archetype `spa` ya genera Angular 22 con la pagina `items` (SDD-007). `--ui=angular` generaria servicio HttpClient, modelo, pagina y ruta con `authGuard` para la entidad, con pruebas Vitest. Exige la capacidad `spa`. El mayor costo no es el generador sino mantener actualizado el patron de la pagina de Items (que cambia con cada version de Angular).
- **React u otros:** no hay archetype de React ni consumidor; no se especifica. Si aparece, se abre SDD propio.
- **Mismo descriptor, otro renderizador:** la ventaja de la fase 2 es que el descriptor YAML no depende del front; cada `--ui` es un renderizador distinto sobre el mismo insumo.
- **Exclusion mutua:** como `web-ui` y `spa` no conviven, un servicio solo admite el `--ui` de su capacidad; el generador valida y no ofrece otro.

## 7. Relacion con otros SDD
| SDD | Relacion |
|---|---|
| 002 | La fase 1 reutiliza su pila (Thymeleaf, HTMX, Pico, `api/web`) y su estilo de fragmentos. |
| 004 | Aporta el archetype `spa`; la fase 3 lo extiende. |
| 005 | Se extiende `NewEntity.java`; se respetan sus reglas (no pisar, tipos, seguridad en pruebas). |
| 006 | Los tres modos de `web-ui` reciben la pantalla por igual; no se generan pantallas con roles. |
| 007 | Su "Fuera de alcance" (ABM de entidades generadas) es exactamente la fase 3 de Angular. |
| 009 | Ortogonal: el generador no debe asumir que `SampleItem` existe. |

## 8. Criterios de aceptacion (fase 1)
| Criterio | Verificacion |
|---|---|
| Sin `--ui`, la salida de `new_entity` es identica a hoy | smoke: diff de arboles generados |
| `--ui=thymeleaf` sin `web-ui` aborta sin escribir y nombra la capacidad faltante | smoke |
| Con `web-ui` (modos A, B y C) la entidad trae controller de vista, DTOs de vista, 3 plantillas y pruebas, y `mvn verify` pasa | servicio generado por modo |
| Alta invalida muestra errores por campo; borrado y edicion funcionan; sin sesion redirige a login | `@WebMvcTest` generados |
| Los 8 tipos y opcionales producen el control HTML correcto | prueba con una entidad de los 8 tipos |
| `ArchitectureTest` falla si `api.web` importa `domain.model` (prueba negativa) | smoke |
| Si algun archivo existe, aborta sin escribir | smoke |
| Version subida, CHANGELOG con la entrada | revision |
| Pantalla probada en navegador real | manual (no automatizable aca; se informa si no se hizo, como en SDD-007) |

## 9. Resiliencia e idempotencia
No hay estado ni procesos: es generacion de archivos. Idempotencia = el generador aborta sin escribir si algun destino existe; re-ejecutarlo tras un fallo parcial no deja mezcla porque primero valida todo y luego escribe. Reinicios de app: no aplica.

## 10. Preguntas abiertas
1. **"Imagenes" en la idea del usuario: que significa?** Posibles lecturas: (a) las propias pantallas renderizadas (la maqueta "se hace pantalla"); (b) capturas PNG de las pantallas generadas, por ejemplo para documentacion o regresion visual con Playwright (SDD-008); (c) assets graficos (iconos, logos) usados por las pantallas; (d) maqueta de imagen como entrada. Recomendacion: leer "imagenes" como (a), es decir maqueta -> pantalla, que es lo que cubre este SDD; si se quisiera (b), es una extension de SDD-008 (capturas en e2e), no del generador. No se asume ninguna sin confirmar.
2. **Quien deja las maquetas y en que formato las recibe hoy?** Si diseno entrega PNG/Figma, el descriptor YAML lo escribe alguien a mano. Recomendacion: aceptarlo; automatizar la lectura de imagenes con IA es un SDD aparte (ver SDD-003).
3. **Carpeta `maquetas/` en el servicio o en el repo del molde?** Recomendacion: en el servicio generado (cada servicio tiene sus pantallas); el molde solo trae una carpeta vacia con README en la fase 2, no antes.
4. **Como se enlaza la pantalla nueva en la navegacion?** Opciones: editar el layout compartido (toca un archivo existente, rompe "nunca pisa"), o un fragmento `nav-entidades` que el generador agrega como archivo nuevo y que el layout incluye en bloque. Recomendacion: la segunda; requiere dejar el hueco de inclusion en el layout del molde (cambio chico en el archetype, dentro de la fase 1).
5. **Fase 1 solo para `web-ui` o tambien para `spa` desde el principio?** Recomendacion: solo `web-ui` ahora, porque es el unico front sin build propio y el menos costoso de verificar; Angular espera su disparador.
6. **La regla ArchUnit rompe hoy el `WebController` de `SampleItem`?** No se verifico en este SDD (no se toco codigo). Recomendacion: verificarlo al empezar la implementacion; si rompe, corregir `SampleItem` con DTOs de vista en el mismo cambio, no dejar excepcion permanente.
7. **Pluralizacion y rutas de pantalla** (`/alumnos` vs `/web/alumnos`): hereda el criterio de `--path=` de SDD-005 o usa un prefijo propio. Recomendacion: ruta de pantalla igual al path REST sin el prefijo `/api/v1`, para no chocar con las cadenas de seguridad por ruta del modo C.

## 11. Limitaciones previstas
- Sin verificacion visual automatica: las pruebas cubren logica y estructura, no apariencia.
- El generador de pantallas no puede cubrir relaciones entre entidades ni listas desplegables de otra entidad.
- Cada nueva version mayor de Thymeleaf/HTMX/Pico obliga a revisar las plantillas generadas.

## 12. Agentes a invocar
- `simplicity-architect` y `adr-engineer`: revision de este SDD antes de aprobar (el recorte por fases es la decision a validar; evaluar si la regla "api.web sin domain.model" merece ADR).
- `java-testing-engineer` (RED) y `spring-boot-engineer` (GREEN) solo para la fase 1, tras aprobacion.
- `diagram-engineer`: opcional, flujo `new_entity --ui` -> archivos generados.
