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
