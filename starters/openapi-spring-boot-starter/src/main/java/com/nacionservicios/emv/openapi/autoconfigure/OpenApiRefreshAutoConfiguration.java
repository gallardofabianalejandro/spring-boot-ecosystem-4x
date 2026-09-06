package com.nacionservicios.emv.openapi.autoconfigure;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springdoc.core.service.OpenAPIService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cloud.context.environment.EnvironmentChangeEvent;
import org.springframework.context.event.EventListener;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;

/**
 * Registrada por separado de {@link ApiDocumentationAutoConfiguration} para que
 * su {@code @ConditionalOnClass(EnvironmentChangeEvent.class)} se evalue de
 * forma independiente -- un consumidor sin spring-cloud sigue teniendo el bean
 * {@code OpenAPI} completo sin cargar esta clase (mismo patron que
 * {@code MdcWebAutoConfiguration} en el core).
 */
@AutoConfiguration(after = ApiDocumentationAutoConfiguration.class)
@ConditionalOnClass({EnvironmentChangeEvent.class, OpenAPIService.class})
@ConditionalOnProperty(prefix = "app.infra.openapi", name = "enabled", matchIfMissing = true)
public class OpenApiRefreshAutoConfiguration {

    private static final Logger log = LoggerFactory.getLogger(OpenApiRefreshAutoConfiguration.class);

    private final ObjectProvider<OpenAPIService> openAPIServiceProvider;

    public OpenApiRefreshAutoConfiguration(ObjectProvider<OpenAPIService> openAPIServiceProvider) {
        this.openAPIServiceProvider = openAPIServiceProvider;
    }

    /** Limpia la cache de SpringDoc cuando cambian properties app.infra.openapi.*. */
    @EventListener(EnvironmentChangeEvent.class)
    public void onEnvironmentChangeEvent(EnvironmentChangeEvent event) {
        if (event.getKeys().stream().noneMatch(key -> key.startsWith("app.infra.openapi"))) {
            return;
        }
        OpenAPIService openAPIService = openAPIServiceProvider.getIfAvailable();
        if (openAPIService == null) {
            return;
        }
        log.info("Propiedades de OpenAPI cambiaron, reseteando cache de SpringDoc");
        try {
            Method resetMethod = openAPIService.getClass().getMethod("reset");
            resetMethod.invoke(openAPIService);
        } catch (NoSuchMethodException e) {
            resetViaCacheField(openAPIService);
        } catch (Exception e) {
            log.warn("No se pudo resetear la cache de SpringDoc: {}", e.getMessage());
        }
    }

    private void resetViaCacheField(OpenAPIService openAPIService) {
        for (Field field : openAPIService.getClass().getDeclaredFields()) {
            if (!field.getName().toLowerCase().contains("cache")) {
                continue;
            }
            try {
                field.setAccessible(true);
                if (field.get(openAPIService) instanceof Map<?, ?> cache) {
                    cache.clear();
                }
            } catch (IllegalAccessException e) {
                log.warn("No se pudo limpiar el campo de cache {}: {}", field.getName(), e.getMessage());
            }
        }
    }
}
