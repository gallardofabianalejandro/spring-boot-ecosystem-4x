package com.nacionservicios.emv.webhook;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;

class WebhookSignatureTest {

    private static final String SECRET = "whsec_test";
    private static final Instant NOW = Instant.parse("2026-12-17T12:00:00Z");
    private static final byte[] BODY = "{ \"id\": \"evt_1\",  \"amount\":10 }".getBytes(StandardCharsets.UTF_8);

    private static String hex(byte[] bytes) {
        var sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    private static String sign(String secret, String timestamp, byte[] body) throws Exception {
        var mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        mac.update((timestamp + ".").getBytes(StandardCharsets.UTF_8));
        return hex(mac.doFinal(body));
    }

    private final WebhookProperties.Provider provider =
            new WebhookProperties.Provider(SECRET, "X-Signature", "X-Timestamp", "X-Event-Id", Duration.ofMinutes(5));
    private final WebhookVerifier verifier = new WebhookVerifier(Clock.fixed(NOW, ZoneOffset.UTC));

    private Map<String, String> headers(String signature, String timestamp) {
        return Map.of("x-signature", signature, "x-timestamp", timestamp, "x-event-id", "evt_1");
    }

    @Test
    void verify_whenSignatureMatchesTheRawBytes_thenAccepted() throws Exception {
        var ts = String.valueOf(NOW.getEpochSecond());

        assertThat(verifier.verify(provider, headers("sha256=" + sign(SECRET, ts, BODY), ts), BODY).valid()).isTrue();
        assertThat(verifier.verify(provider, headers(sign(SECRET, ts, BODY), ts), BODY).valid()).as("sin prefijo").isTrue();
    }

    @Test
    void verify_whenBodyIsReserializedWithOtherWhitespace_thenRejected() throws Exception {
        var ts = String.valueOf(NOW.getEpochSecond());
        var signature = sign(SECRET, ts, BODY);
        var reserialized = "{\"id\":\"evt_1\",\"amount\":10}".getBytes(StandardCharsets.UTF_8);

        assertThat(verifier.verify(provider, headers(signature, ts), reserialized).valid()).isFalse();
    }

    @Test
    void verify_whenWrongSecretOrTamperedBody_thenRejected() throws Exception {
        var ts = String.valueOf(NOW.getEpochSecond());

        assertThat(verifier.verify(provider, headers(sign("otro", ts, BODY), ts), BODY).valid()).isFalse();
        assertThat(verifier.verify(provider, headers(sign(SECRET, ts, BODY), ts), "{}".getBytes(StandardCharsets.UTF_8)).valid()).isFalse();
    }

    @Test
    void verify_whenTimestampIsOutsideTheTolerance_thenRejectedEvenWithAValidSignature() throws Exception {
        var old = String.valueOf(NOW.minusSeconds(600).getEpochSecond());
        var future = String.valueOf(NOW.plusSeconds(600).getEpochSecond());

        assertThat(verifier.verify(provider, headers(sign(SECRET, old, BODY), old), BODY).valid()).isFalse();
        assertThat(verifier.verify(provider, headers(sign(SECRET, future, BODY), future), BODY).valid()).isFalse();
    }

    @Test
    void verify_whenHeadersAreMissingOrMalformed_thenRejected() {
        assertThat(verifier.verify(provider, Map.of(), BODY).valid()).isFalse();
        assertThat(verifier.verify(provider, headers("zz-no-es-hex", "abc"), BODY).valid()).isFalse();
    }
}
