# tenancy-spring-boot-starter

Adds multi-tenancy support to Spring Boot applications. Provides automatic tenant
identification from HTTP headers, thread-local context holder, and MDC integration
for logging.

## What it exposes

| Bean | Condition | Replaceable |
|---|---|---|
| `TenantResolvingFilter` (via `FilterRegistrationBean`) | `@ConditionalOnWebApplication` + `jakarta.servlet.Filter` in classpath | yes, `@ConditionalOnMissingBean` |

Utility classes without beans: `TenantContext` (thread-local holder with static `set`/`get`/`clear` methods).

## Properties (`app.infra.tenancy.*`)

| Property | Type | Default | Description |
|---|---|---|---|
| `app.infra.tenancy.enabled` | boolean | `true` | Enables entire starter |
| `app.infra.tenancy.header-name` | String | `X-Tenant-Id` | HTTP header name for tenant resolution |
| `app.infra.tenancy.required` | boolean | `false` | If true, rejects requests without tenant header with 400 |

## Usage in a consumer

```xml
<dependency>
    <groupId>com.nacionservicios.emv</groupId>
    <artifactId>tenancy-spring-boot-starter</artifactId>
</dependency>
```

### In application code

Inject the tenant identifier in your service:

```java
public class SomeService {
    public void process() {
        String tenantId = TenantContext.get();
        if (tenantId == null) {
            throw new IllegalStateException("No tenant in context");
        }
        // Use tenantId...
    }
}
```

The tenant is also automatically added to MDC under the key `tenantId`, making it
available in structured JSON logs without manual insertion.

## Configuration example

```yaml
app:
  infra:
    tenancy:
      enabled: true
      header-name: X-Tenant-Id
      required: false
```

To require the tenant header on all requests:

```yaml
app:
  infra:
    tenancy:
      required: true
```
