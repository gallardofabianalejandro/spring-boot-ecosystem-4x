package com.nacionservicios.emv.errorhandling.autoconfigure;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.util.List;

/**
 * Prefijo unificado {@code app.infra.errors} (el starter 3.x usaba
 * {@code app.exception}). Record con {@code @DefaultValue} del binder — el
 * original simulaba defaults con un constructor canónico duplicado.
 */
@ConfigurationProperties(prefix = "app.infra.errors")
public record ErrorHandlingProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("false") boolean includeStackTrace,
        @DefaultValue("false") boolean includeCause,
        @DefaultValue("ERROR") String logLevel,
        @DefaultValue({"password", "email", "ssn", "creditCard", "phoneNumber"}) List<String> sensitiveFields,
        @DefaultValue("true") boolean exposeErrorCodes,
        @DefaultValue("https://api.nacionservicios.com.ar/errors") String baseErrorUri
) {

    public boolean shouldLogErrors() {
        return !"OFF".equalsIgnoreCase(logLevel);
    }

    /** Coincidencia exacta, por sufijo ({@code .campo}) o por segmento intermedio (soporta paths anidados tipo user.email). */
    public boolean isSensitiveField(String fieldName) {
        if (fieldName == null || fieldName.isBlank()) {
            return false;
        }
        String lower = fieldName.toLowerCase();
        return sensitiveFields.stream().anyMatch(sensitive -> {
            String s = sensitive.toLowerCase();
            return lower.equals(s) || lower.endsWith("." + s) || lower.contains("." + s + ".");
        });
    }

    public String buildErrorTypeUri(String errorCode) {
        if (errorCode == null || errorCode.isBlank()) {
            return baseErrorUri + "/unknown";
        }
        return baseErrorUri + "/" + errorCode.toLowerCase().replace("_", "-");
    }
}
