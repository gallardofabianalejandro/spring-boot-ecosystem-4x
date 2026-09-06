package com.nacionservicios.emv.mongo.autoconfigure;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.mongodb.config.EnableMongoAuditing;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.mapping.MongoMappingContext;

import java.util.Optional;

/**
 * Auto-configuración del starter de MongoDB con auditoría. Cumple el contrato
 * de starter completo: {@code @ConditionalOnClass}, {@code @ConditionalOnProperty},
 * {@code @ConditionalOnMissingBean}.
 *
 * <p>La auditoría ({@code @EnableMongoAuditing}) se registra en una
 * {@code @Configuration} anidada, condicionada por separado — mismo patrón que
 * {@code persistence-spring-boot-starter} con {@code @EnableJpaAuditing} —
 * para que el consumidor pueda apagar solo la auditoría sin perder el bean
 * {@link AuditorAware}. A diferencia de {@code @EnableJpaAuditing},
 * {@code @EnableMongoAuditing} SÍ necesita un {@link MongoMappingContext} real
 * al arrancar (lo aporta {@code spring-boot-starter-data-mongodb} en toda app
 * real) — de ahí el {@code @ConditionalOnBean} explícito, sin el cual la app
 * no arranca si por algún motivo ese bean no está disponible todavía.
 */
@AutoConfiguration
@EnableConfigurationProperties(MongoPlatformProperties.class)
@ConditionalOnClass(MongoTemplate.class)
@ConditionalOnProperty(prefix = "app.infra.mongo", name = "enabled", matchIfMissing = true)
public class MongoAutoConfiguration {

    /**
     * Bean de AuditorAware que devuelve el nombre de la aplicación.
     * Registrado solo si no existe otro {@code AuditorAware} y si
     * {@code app.infra.mongo.auditing-enabled=true} (default).
     */
    @Bean
    @ConditionalOnMissingBean(AuditorAware.class)
    @ConditionalOnProperty(prefix = "app.infra.mongo", name = "auditing-enabled", matchIfMissing = true)
    public AuditorAware<String> auditorAware(Environment env) {
        String applicationName = env.getProperty("spring.application.name", "unknown-service");
        return () -> Optional.of(applicationName);
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnBean(MongoMappingContext.class)
    @ConditionalOnProperty(prefix = "app.infra.mongo", name = "auditing-enabled", matchIfMissing = true)
    @EnableMongoAuditing
    static class MongoAuditingConfiguration {
    }
}
