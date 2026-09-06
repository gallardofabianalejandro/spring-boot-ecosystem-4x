# ${artifactId}

Generado por `microservice-hexagonal-archetype` sobre `platform-parent` +
`platform-bom` (Spring Boot 4.1 / Java 25).

## Estructura

```
src/main/java/${package}
  domain/{model,port/in,port/out,exception}   sin Lombok, sin deps externas
  application/{usecase,dto}                    records + @Service
  infrastructure/persistence                   adaptador de SampleItemRepository (in-memory de ejemplo)
  api/{rest,request,response}                  controller + records de entrada/salida
```

El ejemplo `SampleItem*` demuestra el flujo completo domain → application →
infrastructure → api. **Reemplazarlo por la lógica de negocio real y borrar
el ejemplo** una vez que el primer caso de uso real esté andando.

## Arrancar

```bash
make build
make run
```

`/actuator/health` debe responder `UP` apenas levanta.

## Agregar un starter

Ver `catalog.json` en la raíz del monorepo `spring-boot-ecosystem-4x` para la
lista completa de starters disponibles y su prefijo de properties. Agregar la
dependencia al `pom.xml` (sin versión — la resuelve `platform-bom`) y las
properties bajo `app.infra.<starter>.*` en `application.yml`.
