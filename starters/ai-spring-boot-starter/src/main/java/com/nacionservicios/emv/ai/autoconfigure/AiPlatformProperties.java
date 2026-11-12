package com.nacionservicios.emv.ai.autoconfigure;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Prefijo unificado {@code app.infra.ai}. */
@ConfigurationProperties(prefix = "app.infra.ai")
public record AiPlatformProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("anthropic") String provider,
        @DefaultValue("1024") int maxTokens,
        @DefaultValue("0.2") double temperature,
        String systemPrompt,
        @DefaultValue("false") boolean allowLiteralApiKey,
        @DefaultValue Redaction redaction,
        @DefaultValue Retry retry) {

    public record Redaction(@DefaultValue("true") boolean enabled) {}

    public record Retry(@DefaultValue("3") int maxAttempts, @DefaultValue("PT0.5S") Duration backoff) {}
}
