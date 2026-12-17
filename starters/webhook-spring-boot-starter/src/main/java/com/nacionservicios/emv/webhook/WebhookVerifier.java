package com.nacionservicios.emv.webhook;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Verifica HMAC-SHA256 sobre {@code timestamp + "." + bytes crudos}. Los bytes se firman tal como llegaron: nunca sobre un
 * cuerpo reparseado o reserializado. Rechaza fechas fuera de la tolerancia (replay). Los headers llegan en minusculas.
 */
public class WebhookVerifier {

    public record Verification(boolean valid, String reason) {
        static Verification ok() {
            return new Verification(true, "ok");
        }

        static Verification rejected(String reason) {
            return new Verification(false, reason);
        }
    }

    private final Clock clock;

    public WebhookVerifier(Clock clock) {
        this.clock = clock;
    }

    public Verification verify(WebhookProperties.Provider provider, Map<String, String> headers, byte[] body) {
        String signature = headers.get(provider.signatureHeader().toLowerCase());
        String timestamp = headers.get(provider.timestampHeader().toLowerCase());
        if (signature == null || timestamp == null) {
            return Verification.rejected("faltan la firma o la fecha");
        }
        long seconds;
        try {
            seconds = Long.parseLong(timestamp.trim());
        } catch (NumberFormatException e) {
            return Verification.rejected("fecha invalida");
        }
        long skew = Math.abs(clock.instant().getEpochSecond() - Instant.ofEpochSecond(seconds).getEpochSecond());
        if (skew > provider.tolerance().toSeconds()) {
            return Verification.rejected("fecha fuera de la tolerancia");
        }
        byte[] received;
        try {
            String hex = signature.trim();
            received = HexFormat.of().parseHex(hex.startsWith("sha256=") ? hex.substring(7) : hex);
        } catch (IllegalArgumentException e) {
            return Verification.rejected("firma no es hexadecimal");
        }
        return MessageDigest.isEqual(received, expected(provider.secret(), timestamp.trim(), body))
                ? Verification.ok() : Verification.rejected("firma no coincide");
    }

    private static byte[] expected(String secret, String timestamp, byte[] body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            mac.update((timestamp + ".").getBytes(StandardCharsets.UTF_8));
            return mac.doFinal(body);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 no disponible", e);
        }
    }
}
