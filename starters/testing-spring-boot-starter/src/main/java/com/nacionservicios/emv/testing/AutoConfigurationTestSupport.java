package com.nacionservicios.emv.testing;

/**
 * Test support utilities for Spring Boot auto-configuration testing.
 * Provides helpers for common testing patterns.
 */
public final class AutoConfigurationTestSupport {

    private AutoConfigurationTestSupport() {
    }

    /**
     * Generate property array for enabling a feature via auto-configuration.
     *
     * @param prefix the property prefix (e.g., "app.infra.core")
     * @return array containing "{prefix}.enabled=true"
     */
    public static String[] withEnabledProperty(String prefix) {
        return new String[]{prefix + ".enabled=true"};
    }
}
