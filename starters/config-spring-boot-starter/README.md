# config-spring-boot-starter

Starter de configuración dinámica con Spring Cloud Config.
Proporciona helpers para refresco de propiedades y listener de cambios.

## Características

- **ConfigRefreshSupport**: Bean helper para resolver propiedades defensivamente desde `Environment`.
- **Listener de cambios**: Loguea cambios de propiedades cuando Spring Cloud Config notifica actualizaciones.
- **Patrón defensivo**: Basado en `spring-openapi-starter` — soluciona el problema de que `@ConfigurationProperties` se bindea ANTES de que Config Server inyecte valores.

## Contexto: El problema de `@ConfigurationProperties` y Spring Cloud Config

Cuando usas `@ConfigurationProperties` en un starter:

1. Spring Boot bindea las propiedades desde `application.yml` en el arranque **early**.
2. Spring Cloud Config inyecta valores desde el servidor **más tarde**, en la fase de bootstrap.
3. Si usas valores por defecto en `@DefaultValue`, podrías obtener el default en vez del valor real del Config Server.

**Solución**: Consultar el `Environment` directamente en tiempo de ejecución si detectas un valor por defecto.

## Properties (`app.infra.config.*`)

| Property | Type | Default | Descripción |
|----------|------|---------|-------------|
| `app.infra.config.enabled` | Boolean | `true` | Activa el starter |
| `app.infra.config.refresh-on-change-event` | Boolean | `true` | Loguea cambios de propiedades |

## Uso

### 1. Usar `ConfigRefreshSupport` para resolver propiedades defensivamente

```java
@Component
@RequiredArgsConstructor
public class MyConfigConsumer {

    private final MyConfigProperties props;
    private final ConfigRefreshSupport configRefresh;
    private final Environment env;

    public void init() {
        String actualTitle = configRefresh.resolveWithFallback(
            env,
            "app.infra.myfeature.title",
            props.title(),
            "Default Title"  // valor por defecto
        );
        // Ahora actualTitle contiene el valor real desde Config Server si está disponible
    }
}
```

### 2. Escuchar cambios de propiedades automáticamente

Cuando Spring Cloud Config notifica cambios, el starter loguea:

```
[INFO] Configuration properties changed via Spring Cloud Config: keys = [app.infra.myfeature.title, app.infra.myfeature.subtitle]
[DEBUG]   - changed property: app.infra.myfeature.title
[DEBUG]   - changed property: app.infra.myfeature.subtitle
```

Simplemente agregá `@RefreshScope` a tus beans si necesitas que se refresque en tiempo de ejecución:

```java
@Component
@RefreshScope  // Se reinicia cuando hay cambios
public class MyDynamicBean {
    // ...
}
```

## Notas de arquitectura

- El starter NO refresca beans automáticamente — necesitas agregar `@RefreshScope` donde sea necesario.
- El listener de cambios es solo para logging — útil para debugging y auditoría.
- `ConfigRefreshSupport` es opcional, solo usalo si tienes problemas con defaults tempanos.

## Cambios respecto de arquitecturas previas

- Puerto a Spring Boot 4.1.1 / Java 25.
- `spring-cloud-starter-config` ahora `optional=true` (ConditionalOnClass sobre RefreshScope).
- Prefijo unificado: `app.infra.config` (antes disperso).
- Patrón defensivo inspirado en `spring-openapi-starter` (resolucion desde Environment).
