package com.nacionservicios.emv.webhook;

import java.time.Duration;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Un proveedor por entrada: {@code app.infra.webhook.providers.<nombre>.secret}. El endpoint es POST /webhooks/{nombre}. */
@ConfigurationProperties(prefix = "app.infra.webhook")
public record WebhookProperties(@DefaultValue("true") boolean enabled, Map<String, Provider> providers) {

    public WebhookProperties {
        providers = providers == null ? Map.of() : providers;
    }

    public record Provider(
            String secret,
            @DefaultValue("X-Signature") String signatureHeader,
            @DefaultValue("X-Timestamp") String timestampHeader,
            @DefaultValue("X-Event-Id") String eventIdHeader,
            @DefaultValue("5m") Duration tolerance) {
    }
}
