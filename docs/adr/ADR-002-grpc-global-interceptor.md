# ADR-002: `MdcPropagatingServerInterceptor` como `@GlobalServerInterceptor`, no cableado manual

**Estado:** ACCEPTED
**Fecha:** 2026-09-13
**Autores:** Usuario + Claude Code
**Contexto:** `grpc-spring-boot-starter` (monorepo `spring-boot-ecosystem-4x`) — aplica a cualquier interceptor de servidor gRPC que el ecosistema agregue a futuro.

## Contexto y problema

Hasta la versión 2.0.0, el starter exponía `MdcPropagatingServerInterceptor` como un bean común, pero
el contrato de uso terminaba ahí: el consumidor tenía que acordarse de agregarlo a mano a su servidor
gRPC (`ServerInterceptors.interceptForward(servicio, interceptor)` o un `@Bean ServerInterceptor` para
que su propia configuración lo recogiera). El README lo dejaba explícito ("el starter proporciona un
bean que debe registrarse en tu servidor gRPC") y hasta anotaba que el registro automático quedaba
para "future releases" cuando Spring gRPC lo soportara.

Ese release ya pasó: Spring Boot 4.1 vendorea `spring-boot-grpc-server`
(`org.springframework.boot.grpc.server.autoconfigure.GrpcServerAutoConfiguration`), que registra un
`DefaultGrpcServiceConfigurer` (de `spring-grpc-core`) responsable de bindear cada `BindableService` con
la lista de interceptores globales. Esa lista la arma
`DefaultGrpcServiceConfigurer.findGlobalInterceptors()` buscando en el `ApplicationContext` beans
`ServerInterceptor` anotados con `@org.springframework.grpc.server.GlobalServerInterceptor` — verificado
abriendo el bytecode real de `spring-boot-grpc-server-4.1.1.jar` y `spring-grpc-core-1.1.1.jar`, no por
changelog.

Dejar el bean del starter sin esa anotación significaba que, para cualquier consumidor que adoptara el
servidor gRPC nativo de Boot (el camino recomendado desde 4.1), el interceptor de este starter
simplemente no se aplicaba — sin error, sin warning, silenciosamente ausente del `correlationId` en los
logs del servicio gRPC. Un starter cuyo propósito es justamente "no te olvides de propagar el
correlation-id" fallando en ese único punto por inercia de un contrato de 2.0.0 que ya no aplica.

Dos problemas adicionales aparecieron al revisar el bean para esta migración, no relacionados con el
mecanismo de registro pero sí con la misma superficie de código:

1. `app.infra.grpc.mdc-propagation-enabled` estaba documentada e inyectada en el constructor del bean,
   pero el bean nunca la leía — letra muerta desde que se escribió.
2. La clave de metadata era el literal `"x-request-id"`, mientras que el core starter define
   `AppConstants.CORRELATION_ID_HEADER` y `AppConstants.CORRELATION_ID_SANITIZE_REGEX` para el mismo
   propósito en HTTP. El valor entrante de metadata gRPC nunca pasaba por el sanitizado — un cliente
   gRPC podía inyectar cualquier caracter de control o de formato JSON directo al MDC y de ahí a los
   logs estructurados.

## Decisión

**Decidimos:**

1. Anotar el bean con `@GlobalServerInterceptor` y `@Order(-100)` (por delante del
   `ObservationGrpcServerInterceptor` de Boot, que corre en `@Order(0)`): el correlation-id queda en el
   MDC antes de que se abra el scope de la observación, así cualquier log emitido durante esa
   observación ya lo tiene.
2. Declarar `org.springframework.grpc:spring-grpc-core` como dependencia `optional` (versión gestionada
   por `spring-boot-dependencies` vía el parent, hoy `1.1.1`) — el starter sigue sin forzar la librería:
   sin ella en el classpath la anotación queda inerte y el bean se sigue registrando igual, disponible
   para cableado manual (la vía que ya existía en 2.0.0 sigue funcionando).
3. Condicionar el bean también a `app.infra.grpc.mdc-propagation-enabled` (antes era decorativa) y
   derivar la clave de metadata de `AppConstants.CORRELATION_ID_HEADER`, más el sanitizado con
   `AppConstants.CORRELATION_ID_SANITIZE_REGEX` y la generación de un id nuevo cuando la metadata no lo
   trae — mismo contrato exacto que `MdcCorrelationIdFilter` del core starter para HTTP.
4. `@AutoConfiguration(afterName = "org.springframework.boot.grpc.server.autoconfigure.GrpcServerAutoConfiguration")`
   por nombre de clase (no por referencia directa a la clase): esa clase vive en un starter opcional
   (`spring-boot-starter-grpc-server`) que este starter no puede declarar como dependencia obligatoria
   sin romper el caso de servidor gRPC construido a mano.

Esto es un cambio de contrato público, no un fix interno: el comportamiento por default pasa de
"inerte hasta que lo cablees" a "activo solo con tener la dependencia del servidor gRPC nativo en el
classpath". Se documenta como tal en el `CHANGELOG.md` (`[2.1.0]`, sección `Changed`) y en el README, con
una tabla explícita de orden de interceptores y el path de migración para quien ya lo cableaba a mano.

## Alternativas consideradas

### Opción A: `@GlobalServerInterceptor` + `@Order(-100)`, dependencia optional del starter externo ← ELEGIDA
- **Pro:** cero configuración para el caso mayoritario (servidor gRPC nativo de Boot 4.1).
- **Pro:** no rompe a quien ya lo cablea a mano — la anotación es aditiva, no reemplaza el mecanismo
  anterior.
- **Contra:** agrega una dependencia optional más al starter (`spring-grpc-core`), aunque sea liviana
  (solo aporta la anotación, no trae runtime de gRPC).
- **Por qué elegida:** resuelve el problema real (interceptor silenciosamente no aplicado) sin quitarle
  al consumidor la opción de seguir administrando el cableado a mano si tiene un servidor gRPC propio.

### Opción B: Mantener el cableado 100% manual, documentar mejor el paso que faltaba ← DESCARTADA
- **Pro:** cero cambio de contrato, cero dependencia nueva.
- **Contra:** no resuelve el problema de fondo — el consumidor sigue teniendo que acordarse de un paso
  que la propia plataforma gRPC de Boot 4.1 ya resuelve sola para el resto de sus interceptores
  (`ObservationGrpcServerInterceptor`, `GrpcExceptionHandlerInterceptor`). Un starter que exige más
  wiring manual que el propio Boot para el mismo tipo de componente no cumple su propósito.
- **Por qué descartada:** perpetúa exactamente el gap que motivó revisar el starter.

### Opción C: Forzar `spring-boot-starter-grpc-server` como dependencia obligatoria (no optional) ← DESCARTADA
- **Pro:** simplifica la autoconfiguración (no hace falta `afterName` por string, ni tolerar la ausencia
  de la anotación).
- **Contra:** rompe a cualquier consumidor que construya su servidor gRPC a mano sin el starter nativo de
  Boot — le trae un servidor gRPC completo (Netty, servlet bridge, etc.) que no pidió.
- **Por qué descartada:** viola el punto 4 del contrato de starters (`@ConditionalOnClass` sobre la
  librería subyacente, starter inerte sin ella) por conveniencia de implementación.

## Consecuencias

### Positivas
- El correlation-id se propaga al MDC en todo servicio que use el servidor gRPC nativo de Boot 4.1 sin
  que el consumidor escriba una línea de configuración — paridad con cómo ya se comporta
  `ObservationGrpcServerInterceptor`.
- Cierra dos bugs reales encontrados al revisar el bean para esta migración: property
  `mdc-propagation-enabled` inerte, y correlation-id entrante sin sanitizar (vector de inyección en
  logs).
- Una sola fuente de verdad para el nombre del header/metadata de correlación
  (`AppConstants.CORRELATION_ID_HEADER`) entre HTTP y gRPC.

### Negativas / trade-offs aceptados
- Cambio de contrato público entre 2.0.0 y 2.1.0: un consumidor que dependía de que el bean *no* se
  aplicara solo (por ejemplo, para aplicarlo en un orden específico junto a otros interceptores propios
  vía su propio cableado) ahora lo tiene activo por default junto con el resto de interceptores globales.
  Mitigado con `@ConditionalOnMissingBean` (un bean propio del mismo tipo sigue ganando) y con
  `app.infra.grpc.mdc-propagation-enabled=false` para apagarlo explícitamente.
- Dependencia optional nueva (`spring-grpc-core`) que solo aporta valor si el consumidor usa el servidor
  gRPC nativo — para el caso de servidor a mano es peso muerto en el árbol de dependencias (aunque no se
  empaqueta si no se declara `compile`/`runtime` explícitamente en el POM del consumidor).

### Neutras / a monitorear
- El criterio de `afterName` por string (en vez de referencia directa a la clase) depende de que el
  paquete `org.springframework.boot.grpc.server.autoconfigure` no cambie en versiones futuras de Boot.
  Si Boot lo mueve, el `afterName` deja de matchear silenciosamente (no falla, solo el orden de
  autoconfiguración deja de estar garantizado) — revisar en cada bump de la versión de Boot del
  `platform-parent`.

## Implementación

- [x] `GrpcAutoConfiguration.mdcPropagatingServerInterceptor()` anotado con `@GlobalServerInterceptor`,
      `@Order(MDC_INTERCEPTOR_ORDER)` (`-100`) y `@ConditionalOnProperty(mdc-propagation-enabled)`.
- [x] `org.springframework.grpc:spring-grpc-core` agregado como dependencia `optional` del starter.
- [x] `MdcPropagatingServerInterceptor` migrado a `AppConstants.CORRELATION_ID_HEADER` +
      `AppConstants.CORRELATION_ID_SANITIZE_REGEX`, con generación de id cuando la metadata no lo trae.
- [x] Tests: bean anotado con `@GlobalServerInterceptor` (`interceptorBeanIsAnnotatedAsGlobalServerInterceptor`),
      orden negativo (`interceptorRunsBeforeBootObservationInterceptor`), arranque sin Spring gRPC en
      el classpath (`whenSpringGrpcAbsent_thenContextStillStartsWithInterceptor`, vía
      `FilteredClassLoader`), y bean ausente con la property apagada.
- [x] README con tabla de orden de interceptores y las dos vías de uso (nativo / manual) documentadas
      por separado.
- [ ] Notificar a los consumidores actuales del starter (si los hay) que dependen del cableado manual:
      con el upgrade a 2.1.0 el interceptor pasa a aplicarse también solo si adoptan
      `spring-boot-starter-grpc-server` — no rompe su cableado existente, pero ahora corre dos veces si
      además lo siguen agregando a mano a un servidor construido explícitamente con
      `ServerInterceptors.interceptForward`.
- Fecha de revisión: cuando Spring Boot mueva o renombre
  `org.springframework.boot.grpc.server.autoconfigure.GrpcServerAutoConfiguration`, o cuando
  `spring-grpc-core` publique una versión que cambie la firma de `@GlobalServerInterceptor` o el
  mecanismo de descubrimiento de `DefaultGrpcServiceConfigurer`.

## Referencias
- `starters/grpc-spring-boot-starter/src/main/java/com/nacionservicios/emv/grpc/autoconfigure/GrpcAutoConfiguration.java`
- `starters/grpc-spring-boot-starter/src/main/java/com/nacionservicios/emv/grpc/interceptor/MdcPropagatingServerInterceptor.java`
- `starters/grpc-spring-boot-starter/README.md` (sección "Orden de interceptores")
- Verificación por bytecode real (no changelog): `spring-boot-grpc-server-4.1.1.jar` →
  `GrpcServerAutoConfiguration`, `GrpcServerObservationAutoConfiguration` (`@Order(0)` confirmado sobre
  `grpcServerObservationInterceptor`); `spring-grpc-core-1.1.1.jar` →
  `org.springframework.grpc.server.GlobalServerInterceptor`,
  `org.springframework.grpc.server.service.DefaultGrpcServiceConfigurer#findGlobalInterceptors`.
