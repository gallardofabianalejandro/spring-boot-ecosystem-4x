# openapi-spring-boot-starter

Port de `spring-openapi-starter` (3.x) a Boot 4 / Java 25. Autoconfigura un
bean `OpenAPI` para SpringDoc con info, contacto, servers, tags y un esquema
de seguridad de API Key -- todo leido de properties.

## Que expone

| Bean | Condicion | Reemplazable |
|---|---|---|
| `OpenAPI` | `org.springdoc.core.service.OpenAPIService` en classpath | si, `@ConditionalOnMissingBean` |
| Listener de `EnvironmentChangeEvent` (limpia cache de SpringDoc) | `EnvironmentChangeEvent` + `OpenAPIService` en classpath (spring-cloud opcional) | no aplica (no es un bean reemplazable, es un `@EventListener`) |

`ApiAnnotations` aporta 9 anotaciones compuestas (`@StandardApiResponses`,
`@CreateApiResponses`, `@UpdateApiResponses`, `@DeleteApiResponses`,
`@IdParam`, `@DataParam`, `@PhoneNumberParam`, `@MobileNumberParam`,
`@CustomerDataParam`, `@CustomerIdParam`) sin bean asociado.

## Properties (`app.infra.openapi.*`)

| Property | Tipo | Default | Descripcion |
|---|---|---|---|
| `app.infra.openapi.enabled` | boolean | `true` | Apaga todo el starter |
| `app.infra.openapi.title` | String | `API Documentation` | Titulo de la API |
| `app.infra.openapi.description` | String | `API Description` | Descripcion |
| `app.infra.openapi.version` | String | `1.0.0` | Version de la especificacion |
| `app.infra.openapi.contact.name` | String | `API Support` | Nombre de contacto |
| `app.infra.openapi.contact.email` | String | - | Email de contacto |
| `app.infra.openapi.contact.url` | String | - | URL de contacto |
| `app.infra.openapi.security.enabled` | boolean | `false` | Agrega esquema de seguridad API Key |
| `app.infra.openapi.security.api-key.header-name` | String | `X-API-Key` | Header de la API Key |
| `app.infra.openapi.servers[n].url` / `.description` | List | - | Servers de la especificacion |
| `app.infra.openapi.tags[n].name` / `.description` | List | - | Tags globales |

## Fix real respecto del 3.x

En el 3.x `servers`, `tags` y `security` estaban declarados en
`ApiDocProperties` pero el bean `OpenAPI` nunca los leia -- quedaban sin
efecto. Aca se aplican de verdad: `.servers(...)`, `.tags(...)` y, si
`security.enabled=true`, un `SecurityScheme` tipo `apiKey` con el
`headerName` configurado.

## Patron de refresco de Config Server (conservado del 3.x)

Si el binding de `@ConfigurationProperties` trae el valor default (porque
Config Server todavia no inyecto nada al momento del arranque), el bean
`OpenAPI` intenta `Environment.getProperty(key)` como fallback. Ver el
`CHANGELOG.md` de `spring-openapi-starter` 3.x (1.0.1 a 1.0.7) para el
historial completo de por que `@RefreshScope` se descarto (rompe
serializacion CGLIB).

## Diseno: por que dos `@AutoConfiguration` separadas

El listener de `EnvironmentChangeEvent` vive en `OpenApiRefreshAutoConfiguration`,
no en la principal -- mismo motivo que `MdcWebAutoConfiguration` en el core:
si el listener estuviera en la clase principal, un consumidor sin
spring-cloud haria explotar la carga de la clase con `NoClassDefFoundError`
al resolver el tipo `EnvironmentChangeEvent` en la firma del metodo, aunque
el resto del starter (el bean `OpenAPI`) no dependa de spring-cloud.

## Uso en un consumidor

```xml
<dependency>
    <groupId>com.nacionservicios.emv</groupId>
    <artifactId>openapi-spring-boot-starter</artifactId>
</dependency>
<dependency>
    <groupId>org.springdoc</groupId>
    <artifactId>springdoc-openapi-starter-webmvc-ui</artifactId>
</dependency>
```
