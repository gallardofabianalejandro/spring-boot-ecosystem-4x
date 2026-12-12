# ADR-014 — El cliente HTTP de la plataforma se arma desde el RestClient.Builder de Boot, con timeouts

**Estado:** aceptada.

**Contexto.** El starter `httpclient` creaba su `RestClient` con `RestClient.builder()` estático. Eso ignoraba los customizers y la observabilidad de Boot (no salía el `traceparent` en las llamadas), no tenía timeouts (un servicio lento colgaba la petición del usuario) y no permitía reenviar el `Authorization` entrante. Salió a la luz en la unidad 4 del lab (basket llama a catalog por red).

**Decisión.**
1. El bean `httpClient` parte del `RestClient.Builder` de la aplicación (o de Boot) y le agrega request factory con timeouts `app.infra.httpclient.connect-timeout` (2 s) y `read-timeout` (3 s), el interceptor de correlation-id y, opcional, el de `Authorization`.
2. `app.infra.httpclient.relay-authorization=true` reenvía el `Authorization` de la petición entrante; por defecto no reenvía nada (un servicio no debe filtrar credenciales sin que se lo pidan). Solo funciona en el hilo de la petición.
3. `resilience` trae `spring-boot-starter-aspectj`: sin AOP, `@CircuitBreaker`/`@Retry` fallan al arrancar. La receta probada: reintentar solo GET y excluir `CallNotPermittedException` del retry.

**Alternativas.** Usar solo `spring.http.clients.*` de Boot (no da defaults de la plataforma ni aplica a este bean con nombre propio); un interceptor de reenvío siempre activo (riesgo de filtrar tokens a terceros).

**Consecuencias.** Cambio compatible: las propiedades nuevas tienen valor por defecto; la aplicación que ya definía su propio `RestClient` llamado `httpClient` sigue mandando. Quien dependía de ausencia de timeouts debe subirlos.
