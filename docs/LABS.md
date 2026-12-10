# Laboratorios: DDD + hexagonal por modulos

Un mismo servicio (cursos e inscripciones) que crece. Cada lab termina con `task test` en verde y `task arch_review`.
Trabajar en una rama por lab y hacer commit al cerrar.

## Preparacion
- Docker Desktop abierto; `mise install` (Java, Maven, task); Claude Code para `task arch_review`.
- Variables `GH_PACKAGES_USER` y `GH_PACKAGES_TOKEN` (ver `PUBLICAR_Y_CONSUMIR.md`).
- Generar el servicio con la capacidad `modules` (selector, `/new-service` o `archetype:generate`). Opcional:
  `module-schemas`, un schema de BD y una carpeta de migraciones por modulo.
- Cada cambio de arquitectura se documenta con una vista general (con iconos) y un detalle de componentes en draw.io,
  sin modificar los anteriores.

## Lab 1 - Un modulo (hexagonal)
1. `task new_entity -- Curso titulo:String cupo:Integer descripcion:String? --module=cursos`
2. Seguir un pedido desde el controller hasta la base: puerto de entrada, caso de uso, puerto de salida, adapter.
3. **Romper:** declarar un `jakarta.persistence.EntityManager` en una clase de `domain` y correr `task arch_check`.

## Lab 2 - Reglas de negocio (agregados)
1. `task new_module -- inscripciones` y `task new_aggregate -- Inscripcion --module=inscripciones`
2. `task new_usecase -- InscribirAlumno --module=inscripciones` (el test nace en rojo).
3. Reglas: no superar el cupo, no inscribir dos veces. Value objects como records.
4. Falta el adapter de persistencia del repositorio: escribirlo con su migracion.
5. **Revisar:** `cupo` negativo y dos actualizaciones simultaneas de un curso (`@Version`).

## Lab 3 - Segundo modulo (limites)
1. `inscripciones` necesita saber el cupo de `cursos`: exponer una API en el paquete base de `cursos`.
2. **Romper:** usar una clase interna de `cursos`; consultar `from curso` desde `inscripciones`.

## Lab 4 - Eventos
1. `task new_event -- AlumnoInscripto --module=inscripciones --listener=cursos`
2. Publicar con `ApplicationEventPublisher` dentro de la transaccion del caso de uso.
3. **Romper:** hacer fallar el listener, mirar la tabla `event_publication` y reprocesar con
   `IncompleteEventPublications`. Verificar que procesar dos veces no duplica el efecto.

## Lab 5 - Integracion externa
Puerto de salida + adapter `@HttpExchange` (capacidades `httpclient` y `resilience`) con capa anticorrupcion.
**Romper:** apagar el servicio externo.

## Lab 6 - Revision
`task arch_review`: que modulos estan acoplados, cuales unir o dividir y si alguno justifica ser un servicio aparte.
