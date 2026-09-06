package com.nacionservicios.emv.config.autoconfigure;

import com.nacionservicios.emv.config.support.ConfigRefreshSupport;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cloud.context.scope.refresh.RefreshScope;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;

/**
 * Auto-configuración del starter de configuración dinámica.
 * Proporciona soporte para Spring Cloud Config con refresco de propiedades.
 *
 * Basado en patrones de spring-openapi-starter:
 * - Bean helper ConfigRefreshSupport para resolver propiedades defensivamente
 * - ConfigurationChangeNotifier para loguear cambios (via listener en el consumidor)
 *
 * Solo se activa si:
 * 1. Spring Cloud Config está en el classpath (ConditionalOnClass sobre RefreshScope)
 * 2. La propiedad app.infra.config.enabled = true (por defecto true)
 */
@AutoConfiguration
@EnableConfigurationProperties(ConfigProperties.class)
@ConditionalOnClass(RefreshScope.class)
@ConditionalOnProperty(prefix = "app.infra.config", name = "enabled", matchIfMissing = true)
@Slf4j
public class ConfigAutoConfiguration {

    /**
     * Bean helper para resolver propiedades desde Environment.
     */
    @Bean
    @ConditionalOnMissingBean(ConfigRefreshSupport.class)
    public ConfigRefreshSupport configRefreshSupport(Environment environment) {
        return new ConfigRefreshSupport(environment);
    }

    /**
     * Bean informativo que loguea la configuración del starter.
     */
    @Bean
    public ConfigurationChangeNotifier configurationChangeNotifier(ConfigProperties properties) {
        log.info("Config starter initialized: refreshOnChangeEvent={}", properties.refreshOnChangeEvent());
        return new ConfigurationChangeNotifier(properties);
    }

    /**
     * Helper class que proporciona notificación de cambios.
     * Los consumidores pueden usar este bean para reaccionar a cambios.
     */
    @Slf4j
    static class ConfigurationChangeNotifier {

        private final ConfigProperties properties;

        public ConfigurationChangeNotifier(ConfigProperties properties) {
            this.properties = properties;
        }

        /**
         * Informa sobre cambios de propiedades (puede ser llamado desde beans con @RefreshScope).
         *
         * @param changedKeys Lista de claves que cambiaron
         */
        public void notifyChanges(java.util.Set<String> changedKeys) {
            if (!properties.refreshOnChangeEvent() || changedKeys.isEmpty()) {
                return;
            }
            log.info("Configuration properties changed: keys = {}", changedKeys);
            changedKeys.forEach(key -> log.debug("  - changed property: {}", key));
        }
    }
}
