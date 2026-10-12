package com.nacionservicios.emv.observability.logging;

import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.util.Map;

/**
 * Garantiza el campo {@code application} en el JSON de logs estructurados de Boot.
 *
 * <p>Boot 4 emite logs JSON de forma nativa con
 * {@code logging.structured.format.console=logstash|ecs|gelf} — sin
 * {@code logstash-logback-encoder} ni {@code logback-spring.xml}. Lo único que no
 * trae es el campo de plataforma {@code application}, que cada servicio tendría que
 * acordarse de agregar con {@code logging.structured.json.add.application}.
 *
 * <p>Este post-processor lo agrega como default de menor precedencia, y sólo cuando
 * el consumidor ya activó logs estructurados. Es decir:
 *
 * <ul>
 *   <li>Sin {@code logging.structured.format.*} → no hace nada: nadie convierte los
 *       logs de consola de un entorno local a JSON por tener el starter.</li>
 *   <li>Con {@code logging.structured.format.*} → agrega
 *       {@code logging.structured.json.add.application} si el consumidor no lo
 *       definió (se agrega con {@code addLast}, así cualquier valor propio gana).</li>
 *   <li>Con {@code app.infra.observability.enabled=false} → no hace nada.</li>
 * </ul>
 *
 * <p>Corre antes de que se inicialice el logging:
 * {@code EnvironmentPostProcessorApplicationListener} tiene orden
 * {@code HIGHEST_PRECEDENCE + 10} y {@code LoggingApplicationListener}
 * {@code HIGHEST_PRECEDENCE + 20}.
 */
public class StructuredLoggingEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    static final String PROPERTY_SOURCE_NAME = "platformStructuredLoggingDefaults";
    static final String APPLICATION_FIELD_PROPERTY = "logging.structured.json.add.application";

    private static final String ENABLED_PROPERTY = "app.infra.observability.enabled";
    private static final String CONSOLE_FORMAT_PROPERTY = "logging.structured.format.console";
    private static final String FILE_FORMAT_PROPERTY = "logging.structured.format.file";
    private static final String APPLICATION_NAME_PLACEHOLDER = "${spring.application.name:unknown}";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        if (!environment.getProperty(ENABLED_PROPERTY, Boolean.class, Boolean.TRUE)) {
            return;
        }
        if (!structuredLoggingRequested(environment)) {
            return;
        }
        if (environment.getPropertySources().contains(PROPERTY_SOURCE_NAME)) {
            return;
        }
        environment.getPropertySources().addLast(new MapPropertySource(PROPERTY_SOURCE_NAME,
                Map.of(APPLICATION_FIELD_PROPERTY, APPLICATION_NAME_PLACEHOLDER)));
    }

    private boolean structuredLoggingRequested(ConfigurableEnvironment environment) {
        return hasText(environment.getProperty(CONSOLE_FORMAT_PROPERTY))
                || hasText(environment.getProperty(FILE_FORMAT_PROPERTY));
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }
}
