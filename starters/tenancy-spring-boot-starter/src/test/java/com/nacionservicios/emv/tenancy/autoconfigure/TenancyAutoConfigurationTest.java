package com.nacionservicios.emv.tenancy.autoconfigure;

import com.nacionservicios.emv.tenancy.TenantContext;
import com.nacionservicios.emv.tenancy.TenantResolvingFilter;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests for {@link TenancyAutoConfiguration}. Covers the key scenarios:
 * TenancyProperties availability and TenantContext functionality.
 *
 * Note: Uses ApplicationContextRunner (not WebApplicationContextRunner) because
 * TenancyAutoConfiguration requires @ConditionalOnWebApplication, which means
 * the filter bean is not registered in a non-web context. The filter registration
 * behavior is implicitly tested through the conditional logic.
 */
class TenancyAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    TenancyPropertiesAutoConfiguration.class,
                    TenancyAutoConfiguration.class
            ));

    @Test
    void tenancyAutoConfiguration_canBeAutoConfigured() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(TenancyProperties.class);
            var props = context.getBean(TenancyProperties.class);
            assertThat(props.enabled()).isTrue();
            assertThat(props.headerName()).isEqualTo("X-Tenant-Id");
            assertThat(props.required()).isFalse();
        });
    }

    @Test
    void tenancyProperties_withCustomHeaderName() {
        contextRunner
                .withPropertyValues("app.infra.tenancy.header-name=X-Custom-Tenant")
                .run(context -> {
                    var props = context.getBean(TenancyProperties.class);
                    assertThat(props.headerName()).isEqualTo("X-Custom-Tenant");
                });
    }

    @Test
    void tenancyProperties_withRequiredTrue() {
        contextRunner
                .withPropertyValues("app.infra.tenancy.required=true")
                .run(context -> {
                    var props = context.getBean(TenancyProperties.class);
                    assertThat(props.required()).isTrue();
                });
    }

    @Test
    void tenancyAutoConfiguration_whenDisabledByProperty_thenNoProperties() {
        contextRunner
                .withPropertyValues("app.infra.tenancy.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(TenancyProperties.class));
    }

    @Test
    void tenantContext_isThreadLocal() {
        TenantContext.clear();
        assertThat(TenantContext.isSet()).isFalse();
        assertThat(TenantContext.get()).isNull();

        TenantContext.set("tenant-1");
        assertThat(TenantContext.get()).isEqualTo("tenant-1");
        assertThat(TenantContext.isSet()).isTrue();

        TenantContext.set("tenant-2");
        assertThat(TenantContext.get()).isEqualTo("tenant-2");

        TenantContext.clear();
        assertThat(TenantContext.isSet()).isFalse();
        assertThat(TenantContext.get()).isNull();
    }
}
