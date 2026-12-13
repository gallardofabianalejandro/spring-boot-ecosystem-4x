package com.nacionservicios.emv.testing;

import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * PostgreSQL container for integration tests using Testcontainers.
 * Uses the postgres:16-alpine image as the standard for the ecosystem.
 *
 * Usage:
 * <pre>
 * &#64;Testcontainers
 * class MyDatabaseTest {
 *     &#64;Container
 *     static PlatformPostgresContainer postgres = new PlatformPostgresContainer();
 *
 *     &#64;Test
 *     void testDatabaseConnectivity() {
 *         String jdbcUrl = postgres.getJdbcUrl();
 *         // Use the JDBC URL to connect...
 *     }
 * }
 * </pre>
 */
/** @deprecated usar {@code @ServiceConnection} sobre un bean {@code PostgreSQLContainer} (Spring Boot lo conecta solo). */
@Deprecated(since = "2.12.0")
public class PlatformPostgresContainer extends PostgreSQLContainer {

    public PlatformPostgresContainer() {
        super("postgres:16-alpine");
        // Default credentials for testing
        withDatabaseName("testdb");
        withUsername("testuser");
        withPassword("testpass");
    }
}
