# error-handling-spring-boot-starter

Port de `exception-handling-spring-boot-starter` (3.x) a Boot 4 / Java 25.
RFC-9457 (`ProblemDetail`) + jerarquía de excepciones de dominio.

## Fixes respecto del 3.x

| Problema en 3.x | Fix acá |
|---|---|
| `spring-boot-starter-web` compile obligatoria | `spring-web` `optional=true` + `@ConditionalOnClass` |
| Se activa siempre, sin condición | `@ConditionalOnWebApplication` + `@ConditionalOnProperty` |
| `@Autowired(required=false)` en field de `Tracer` | `ObjectProvider<Tracer>` en el constructor |
| `ExceptionHandlingStarterConfiguration` vacía, no referenciada | eliminada |
| Prefijo `app.exception` | unificado a `app.infra.errors` |
| Códigos genéricos duplicados en accounts/cards/loans | `CommonErrorCodes` |

## Properties (`app.infra.errors.*`)

Ver `additional-spring-configuration-metadata.json`. Nunca poner
`include-stack-trace: true` en producción.

## Uso

```java
public MiExcepcion miExcepcion() {
    return BusinessException.builder()
        .errorCode(MisErrorCodes.MI_CODIGO)
        .message("detalle")
        .build();
}
```

## Cambios 2.0.2
- `BadRequestException` y `CommonErrorCodes.BAD_REQUEST` (400); 400 tambien para cuerpo ilegible, parametro faltante y tipo invalido.
- Las excepciones de Spring MVC con status propio (404, 405, 415...) conservan su status: antes se devolvian como 500.
- Si el cliente pide `text/html` (navegador), el handler relanza para que Boot muestre la pagina de error.
- `jakarta.servlet-api` pasa a `provided`.

## Tabla unica de errores para otros transportes
`DomainErrorCatalog.resolve(ex)` devuelve `Entry(code, message, httpStatus, grpcCode)` para una `BaseDomainException`; `unexpected()` da la respuesta generica (INTERNAL_SERVER_ERROR, 500, `GrpcCode.INTERNAL`) y `grpcFromHttp(int)` la correspondencia HTTP -> gRPC. `GrpcCode` usa los nombres de `io.grpc.Status.Code` (`Status.Code.valueOf(name())`) y `number()` el valor del protocolo. GraphQL y gRPC la consumen; el handler REST sigue usando `ErrorCode.httpStatus()`.
