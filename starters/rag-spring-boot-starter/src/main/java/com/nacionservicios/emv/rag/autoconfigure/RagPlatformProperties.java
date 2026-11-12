package com.nacionservicios.emv.rag.autoconfigure;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "app.infra.rag")
public record RagPlatformProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("4") int topK,
        @DefaultValue("0.6") double similarityThreshold,
        @DefaultValue("800") int chunkSize,
        @DefaultValue("100") int chunkOverlap,
        @DefaultValue("No tengo informacion suficiente para responder.") String noAnswerMessage) {}
