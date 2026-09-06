# testing-spring-boot-starter

Test utilities for the Spring Boot ecosystem. Provides Testcontainers integration,
database containers, and common test fixtures for integration testing.

**Note**: This starter is scope=test only. Add it as a test dependency, not as
a regular dependency.

## What it provides

| Utility | Purpose |
|---------|---------|
| `PlatformPostgresContainer` | PostgreSQL 16 Alpine container for integration tests (extends Testcontainers) |
| `AutoConfigurationTestSupport` | Helpers for auto-configuration property testing |

## Usage

Add to your `pom.xml`:

```xml
<dependency>
    <groupId>com.nacionservicios.emv</groupId>
    <artifactId>testing-spring-boot-starter</artifactId>
    <scope>test</scope>
</dependency>
```

### PostgreSQL Container

Use `@Testcontainers` and `@Container` to spin up a PostgreSQL database for tests:

```java
@Testcontainers
class MyDatabaseTest {
    @Container
    static PlatformPostgresContainer postgres = new PlatformPostgresContainer();

    @Test
    void testWithDatabase() throws Exception {
        try (Connection conn = postgres.createConnection("")) {
            // Use the connection for testing...
        }
    }
}
```

The container defaults:
- Image: `postgres:16-alpine`
- Database: `testdb`
- Username: `testuser`
- Password: `testpass`

### Auto-Configuration Testing

Use `AutoConfigurationTestSupport` to generate property arrays for testing:

```java
String[] properties = AutoConfigurationTestSupport.withEnabledProperty("app.infra.core");
// Returns: ["app.infra.core.enabled=true"]

contextRunner.withPropertyValues(properties).run(context -> {
    // Test configuration behavior...
});
```

## Requirements

- Docker must be available and running for Testcontainers to work
- JDK 25+
- Spring Boot 4.1.1+

## Known Limitations

- `PlatformPostgresContainer` requires Docker. If Docker is unavailable, tests using
  this container may fail at runtime. Consider using `@Disabled` or docker-specific
  test profiles if Docker is not available in your environment.
