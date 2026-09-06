package com.nacionservicios.emv.testing;

import org.testcontainers.containers.PostgreSQLContainer;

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
public class PlatformPostgresContainer extends PostgreSQLContainer<PlatformPostgresContainer> {

    public PlatformPostgresContainer() {
        super("postgres:16-alpine");
        // Default credentials for testing
        withDatabaseName("testdb");
        withUsername("testuser");
        withPassword("testpass");
    }
}
