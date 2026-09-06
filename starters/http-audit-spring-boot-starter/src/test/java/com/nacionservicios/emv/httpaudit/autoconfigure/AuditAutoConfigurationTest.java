package com.nacionservicios.emv.httpaudit.autoconfigure;

import com.nacionservicios.emv.httpaudit.core.RequestAuditFilter;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

class AuditAutoConfigurationTest {

    private final WebApplicationContextRunner contextRunner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(AuditAutoConfiguration.class));

    @Test
    void auditFilterRegistration_whenEnabled_thenRegistersDefaultBean() {
        contextRunner.run(context -> assertThat(context).hasBean("auditFilterRegistration"));
    }

    @Test
    void auditFilterRegistration_whenDisabledByProperty_thenNoBean() {
        contextRunner
                .withPropertyValues("app.infra.httpaudit.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean("auditFilterRegistration"));
    }

    @Test
    void auditFilterRegistration_whenUserRequestAuditFilterBeanPresent_thenBacksOff() {
        contextRunner
                .withUserConfiguration(CustomAuditFilterConfig.class)
                .run(context -> assertThat(context).doesNotHaveBean("auditFilterRegistration"));
    }

    @Configuration
    static class CustomAuditFilterConfig {
        @Bean
        RequestAuditFilter requestAuditFilter() {
            return new RequestAuditFilter("custom-service", false);
        }
    }
}
