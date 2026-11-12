package com.nacionservicios.emv.vectorstore.autoconfigure;

import java.util.HashMap;
import java.util.Map;
import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

/**
 * Defaults de menor precedencia: el esquema lo crea Flyway (no Spring AI), indice HNSW con distancia coseno,
 * dimension unica para el script y para el store. Cualquier valor del servicio gana.
 */
public class VectorStoreDefaultsEnvironmentPostProcessor implements EnvironmentPostProcessor {

    static final String SOURCE_NAME = "platformVectorStoreDefaults";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        if (!environment.getProperty("app.infra.vectorstore.enabled", Boolean.class, Boolean.TRUE)
                || environment.getPropertySources().contains(SOURCE_NAME)) {
            return;
        }
        String dimensions = environment.getProperty("app.infra.vectorstore.dimensions", "384");
        Map<String, Object> defaults = new HashMap<>();
        defaults.put("spring.ai.vectorstore.pgvector.initialize-schema", "false");
        defaults.put("spring.ai.vectorstore.pgvector.index-type", "HNSW");
        defaults.put("spring.ai.vectorstore.pgvector.distance-type", "COSINE_DISTANCE");
        defaults.put("spring.ai.vectorstore.pgvector.dimensions", dimensions);
        defaults.put("spring.flyway.placeholders.vectorDimensions", dimensions);
        defaults.put("spring.flyway.locations", "classpath:db/migration,classpath:db/vectorstore");
        environment.getPropertySources().addLast(new MapPropertySource(SOURCE_NAME, defaults));
    }
}
