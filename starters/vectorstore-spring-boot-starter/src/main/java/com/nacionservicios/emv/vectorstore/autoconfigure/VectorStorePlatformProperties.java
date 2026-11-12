package com.nacionservicios.emv.vectorstore.autoconfigure;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Prefijo {@code app.infra.vectorstore}. {@code dimensions} debe coincidir con el modelo de embeddings. */
@ConfigurationProperties(prefix = "app.infra.vectorstore")
public record VectorStorePlatformProperties(
        @DefaultValue("true") boolean enabled, @DefaultValue("384") int dimensions) {}
