package com.nacionservicios.emv.config.support;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.env.Environment;

/**
 * Helper para resolver propiedades con fallback desde Environment.
 * Basado en el patrón de spring-openapi-starter: @ConfigurationProperties se bindea
 * ANTES que Spring Cloud Config inyecte valores reales, así que necesitamos
 * consultar el Environment directamente si detectamos un valor por defecto.
 *
 * Ejemplo:
 * {@code
 * if (currentBoundValue == defaultValue) {
 *     String actualValue = configRefreshSupport.resolveWithFallback(env, "app.infra.openapi.title", currentBoundValue, defaultValue);
 * }
 * }
 */
@Slf4j
@RequiredArgsConstructor
public class ConfigRefreshSupport {

    private final Environment environment;

    /**
     * Resuelve una propiedad consultando el Environment si el valor actual
     * coincide con el valor por defecto (indicativo de que no se bindió correctamente).
     *
     * @param env                  Spring Environment
     * @param key                  Clave de la propiedad (ej: "app.infra.openapi.title")
     * @param currentBoundValue    Valor que se bindió desde @ConfigurationProperties
     * @param defaultValue         Valor por defecto definido en @DefaultValue
     * @return Valor real desde Environment si está disponible, o currentBoundValue
     */
    public String resolveWithFallback(Environment env, String key, String currentBoundValue, String defaultValue) {
        if (currentBoundValue != null && currentBoundValue.equals(defaultValue)) {
            String envValue = env.getProperty(key);
            if (envValue != null && !envValue.equals(defaultValue)) {
                log.debug("Fallback property resolution: {} = {} (from Environment)", key, envValue);
                return envValue;
            }
        }
        return currentBoundValue;
    }

    /**
     * Resuelve una propiedad consultando el Environment si el valor actual es null.
     *
     * @param env                  Spring Environment
     * @param key                  Clave de la propiedad
     * @param currentBoundValue    Valor que se bindió desde @ConfigurationProperties (puede ser null)
     * @return Valor real desde Environment si está disponible y currentBoundValue es null
     */
    public String resolveIfNull(Environment env, String key, String currentBoundValue) {
        if (currentBoundValue == null) {
            String envValue = env.getProperty(key);
            if (envValue != null) {
                log.debug("Resolved null property from Environment: {} = {}", key, envValue);
                return envValue;
            }
        }
        return currentBoundValue;
    }

    /**
     * Verifica si una propiedad está presente en el Environment (independientemente
     * del valor bound).
     *
     * @param key Clave de la propiedad
     * @return true si la propiedad existe en el Environment
     */
    public boolean containsProperty(String key) {
        return environment.containsProperty(key);
    }

    /**
     * Obtiene una propiedad directamente desde el Environment como String.
     *
     * @param key          Clave de la propiedad
     * @param defaultValue Valor por defecto si no existe
     * @return Valor desde Environment o defaultValue
     */
    public String getProperty(String key, String defaultValue) {
        return environment.getProperty(key, String.class, defaultValue);
    }
}
