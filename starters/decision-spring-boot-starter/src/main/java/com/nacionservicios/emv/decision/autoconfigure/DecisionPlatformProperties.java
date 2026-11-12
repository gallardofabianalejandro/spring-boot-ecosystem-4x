package com.nacionservicios.emv.decision.autoconfigure;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "app.infra.decision")
public record DecisionPlatformProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("rules") String provider,
        @DefaultValue("0.0") double minConfidence,
        List<String> allowedFields,
        @DefaultValue Jev jev) {

    public DecisionPlatformProperties {
        allowedFields = allowedFields == null ? List.of() : List.copyOf(allowedFields);
    }

    public record Jev(
            @DefaultValue("https://api.typesafe.ai") String baseUrl,
            String apiKey,
            @DefaultValue("jev-latest") String model,
            @DefaultValue("PT2S") Duration timeout) {

        @Override
        public String toString() {
            return "Jev[baseUrl=" + baseUrl + ", apiKey=[REDACTED], model=" + model + ", timeout=" + timeout + "]";
        }
    }
}
