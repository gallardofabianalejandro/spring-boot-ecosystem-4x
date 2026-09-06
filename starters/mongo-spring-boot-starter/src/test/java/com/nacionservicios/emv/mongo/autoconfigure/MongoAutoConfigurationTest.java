package com.nacionservicios.emv.mongo.autoconfigure;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.mongodb.core.mapping.MongoMappingContext;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class MongoAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(MongoAutoConfiguration.class));

    @Test
    void whenEnabledByDefault_thenPropertiesBeanIsRegistered() {
        contextRunner
                .withPropertyValues("spring.application.name=test-service")
                .run(context -> assertThat(context).hasSingleBean(MongoPlatformProperties.class));
    }

    @Test
    void whenMongoMappingContextPresent_thenAuditingHandlerIsRegistered() {
        contextRunner
                .withPropertyValues("spring.application.name=test-service")
                .withUserConfiguration(MongoMappingContextConfig.class)
                .run(context -> assertThat(context).hasBean("mongoAuditingHandler"));
    }

    @Test
    void whenNoMongoMappingContext_thenStartsWithoutAuditingHandler() {
        // Sin la infraestructura real de Mongo (que en una app real la aporta
        // spring-boot-starter-data-mongodb), el @ConditionalOnBean evita que
        // @EnableMongoAuditing intente arrancar sin su dependencia -- no debe
        // romper el contexto.
        contextRunner
                .withPropertyValues("spring.application.name=test-service")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean("mongoAuditingHandler");
                });
    }

    @Test
    void whenDisabledByProperty_thenNoAutoConfiguration() {
        contextRunner
                .withPropertyValues("app.infra.mongo.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(MongoPlatformProperties.class));
    }

    @Test
    void whenPropertiesProvided_thenBindsCorrectly() {
        contextRunner
                .withPropertyValues(
                        "app.infra.mongo.enabled=true",
                        "app.infra.mongo.auditing-enabled=false"
                )
                .run(context -> {
                    MongoPlatformProperties props = context.getBean(MongoPlatformProperties.class);
                    assertThat(props.enabled()).isTrue();
                    assertThat(props.auditingEnabled()).isFalse();
                });
    }

    @Test
    void whenUserBeanPresent_thenBacksOff() {
        contextRunner
                .withPropertyValues("spring.application.name=test-service")
                .withUserConfiguration(CustomAuditorAwareConfig.class)
                .run(context -> {
                    AuditorAware<String> auditor = context.getBean(AuditorAware.class);
                    assertThat(auditor).isInstanceOf(CustomAuditorAwareConfig.MarkerAuditorAware.class);
                });
    }

    @Configuration
    static class MongoMappingContextConfig {
        @Bean
        MongoMappingContext mongoMappingContext() {
            return new MongoMappingContext();
        }
    }

    @Configuration
    static class CustomAuditorAwareConfig {

        @Bean
        AuditorAware<String> auditorAware() {
            return new MarkerAuditorAware();
        }

        static class MarkerAuditorAware implements AuditorAware<String> {
            @Override
            public Optional<String> getCurrentAuditor() {
                return Optional.of("custom-auditor");
            }
        }
    }
}
