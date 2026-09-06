package com.nacionservicios.emv.testing;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link AutoConfigurationTestSupport}.
 */
class AutoConfigurationTestSupportTest {

    @Test
    void withEnabledProperty_returnsPropertyArray() {
        String[] properties = AutoConfigurationTestSupport.withEnabledProperty("app.infra.core");

        assertThat(properties).hasSize(1);
        assertThat(properties[0]).isEqualTo("app.infra.core.enabled=true");
    }

    @Test
    void withEnabledProperty_worksWithDifferentPrefixes() {
        String[] result1 = AutoConfigurationTestSupport.withEnabledProperty("app.infra.tenancy");
        String[] result2 = AutoConfigurationTestSupport.withEnabledProperty("app.custom.feature");

        assertThat(result1[0]).isEqualTo("app.infra.tenancy.enabled=true");
        assertThat(result2[0]).isEqualTo("app.custom.feature.enabled=true");
    }
}
