package com.nacionservicios.emv.graphql.env;

import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.Profiles;

import java.util.Map;

/**
 * Con perfil production/prod apaga introspeccion y GraphiQL, salvo
 * {@code app.infra.graphql.introspection-in-production=true}. En otros perfiles no toca nada.
 */
public class ProductionDefaultsEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    static final String PROPERTY_SOURCE_NAME = "platformGraphQlProductionDefaults";

    private static final String ENABLED = "app.infra.graphql.enabled";
    private static final String OPT_IN = "app.infra.graphql.introspection-in-production";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        if (!environment.getProperty(ENABLED, Boolean.class, Boolean.TRUE)
                || environment.getProperty(OPT_IN, Boolean.class, Boolean.FALSE)
                || !environment.acceptsProfiles(Profiles.of("production", "prod"))
                || environment.getPropertySources().contains(PROPERTY_SOURCE_NAME)) {
            return;
        }
        environment.getPropertySources().addFirst(new MapPropertySource(PROPERTY_SOURCE_NAME, Map.of(
                "spring.graphql.schema.introspection.enabled", "false",
                "spring.graphql.graphiql.enabled", "false")));
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }
}
