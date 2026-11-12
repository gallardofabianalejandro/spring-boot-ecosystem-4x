package com.nacionservicios.emv.ai.guard;

import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.origin.OriginTrackedValue;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.EnumerablePropertySource;
import org.springframework.core.env.PropertySource;

/**
 * Falla el arranque si una API key de {@code spring.ai.*.api-key} esta escrita literal en un archivo de
 * configuracion. Las keys deben venir de variable de entorno o Secret Manager (placeholder {@code ${...}}).
 */
public class ApiKeyLiteralGuard implements EnvironmentPostProcessor {

    private static final String ENABLED = "app.infra.ai.enabled";
    private static final String ALLOW_LITERAL = "app.infra.ai.allow-literal-api-key";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        if (!environment.getProperty(ENABLED, Boolean.class, Boolean.TRUE)
                || environment.getProperty(ALLOW_LITERAL, Boolean.class, Boolean.FALSE)) {
            return;
        }
        List<String> offenders = new ArrayList<>();
        for (PropertySource<?> source : environment.getPropertySources()) {
            if (!isConfigFile(source) || !(source instanceof EnumerablePropertySource<?> enumerable)) {
                continue;
            }
            for (String name : enumerable.getPropertyNames()) {
                if (isApiKeyProperty(name) && isLiteral(enumerable.getProperty(name))) {
                    offenders.add(name);
                }
            }
        }
        if (!offenders.isEmpty()) {
            throw new IllegalStateException("API key literal en archivo de configuracion: " + offenders
                    + ". Usar una variable de entorno o Secret Manager (ej. ${ANTHROPIC_API_KEY})."
                    + " Para pruebas locales descartables: app.infra.ai.allow-literal-api-key=true");
        }
    }

    private static boolean isApiKeyProperty(String name) {
        return (name.startsWith("spring.ai.") && name.endsWith(".api-key"))
                || name.equals("app.infra.decision.jev.api-key");
    }

    private static boolean isConfigFile(PropertySource<?> source) {
        String name = source.getName();
        return name.startsWith("Config resource") || name.startsWith("applicationConfig");
    }

    private static boolean isLiteral(Object value) {
        Object raw = value instanceof OriginTrackedValue tracked ? tracked.getValue() : value;
        if (!(raw instanceof String s) || s.isBlank()) {
            return false;
        }
        return !s.trim().startsWith("${");
    }
}
