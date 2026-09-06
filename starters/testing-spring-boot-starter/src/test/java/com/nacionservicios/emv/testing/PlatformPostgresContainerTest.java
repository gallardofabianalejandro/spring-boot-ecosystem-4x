package com.nacionservicios.emv.testing;

import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration test demonstrating {@link PlatformPostgresContainer} usage.
 * Requires Docker to be running and available.
 *
 * If Docker is not available, this test may be disabled at runtime.
 */
@Testcontainers
class PlatformPostgresContainerTest {

    @Container
    static final PlatformPostgresContainer postgres = new PlatformPostgresContainer();

    @Test
    void postgresContainer_startedAndConnectable() throws Exception {
        assertThat(postgres.isRunning()).isTrue();

        try (Connection connection = postgres.createConnection("");
             Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery("SELECT 1")) {

            assertThat(resultSet.next()).isTrue();
            assertThat(resultSet.getInt(1)).isEqualTo(1);
        }
    }

    @Test
    void postgresContainer_providesJdbcUrl() {
        String jdbcUrl = postgres.getJdbcUrl();
        assertThat(jdbcUrl).startsWith("jdbc:postgresql://");
        assertThat(jdbcUrl).contains("testdb");
    }

    @Test
    void postgresContainer_providesUsername() {
        assertThat(postgres.getUsername()).isEqualTo("testuser");
    }

    @Test
    void postgresContainer_providesPassword() {
        assertThat(postgres.getPassword()).isEqualTo("testpass");
    }
}
