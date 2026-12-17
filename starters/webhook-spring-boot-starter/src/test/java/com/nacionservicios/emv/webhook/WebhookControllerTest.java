package com.nacionservicios.emv.webhook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class WebhookControllerTest {

    private static final Instant NOW = Instant.parse("2026-12-17T12:00:00Z");
    private static final String TS = String.valueOf(NOW.getEpochSecond());
    private static final byte[] BODY = "{ \"id\":\"evt_1\" ,\"amount\": 10 }".getBytes(StandardCharsets.UTF_8);

    private final WebhookInbox inbox = mock(WebhookInbox.class);
    private final WebhookProperties props = new WebhookProperties(true, Map.of("pagos",
            new WebhookProperties.Provider("whsec", "X-Signature", "X-Timestamp", "X-Event-Id", Duration.ofMinutes(5))));
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(
            new WebhookController(props, new WebhookVerifier(Clock.fixed(NOW, ZoneOffset.UTC)), inbox)).build();

    private static String sign(byte[] body) throws Exception {
        var mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec("whsec".getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        mac.update((TS + ".").getBytes(StandardCharsets.UTF_8));
        var sb = new StringBuilder("sha256=");
        for (byte b : mac.doFinal(body)) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    @Test
    void receive_whenSignatureIsValid_thenStoresTheExactBytesAndAnswers200() throws Exception {
        when(inbox.accept(eq("pagos"), eq("evt_1"), any())).thenReturn(WebhookInbox.Result.ACCEPTED);

        mvc.perform(post("/webhooks/pagos").contentType(MediaType.APPLICATION_JSON).content(BODY)
                        .header("X-Signature", sign(BODY)).header("X-Timestamp", TS).header("X-Event-Id", "evt_1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("accepted"));

        var captor = ArgumentCaptor.forClass(byte[].class);
        verify(inbox).accept(eq("pagos"), eq("evt_1"), captor.capture());
        assertThat(captor.getValue()).isEqualTo(BODY);
    }

    @Test
    void receive_whenTheEventWasAlreadyReceived_thenAnswers200SoTheSenderStopsRetrying() throws Exception {
        when(inbox.accept(eq("pagos"), eq("evt_1"), any())).thenReturn(WebhookInbox.Result.DUPLICATE);

        mvc.perform(post("/webhooks/pagos").contentType(MediaType.APPLICATION_JSON).content(BODY)
                        .header("X-Signature", sign(BODY)).header("X-Timestamp", TS).header("X-Event-Id", "evt_1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("duplicate"));
    }

    @Test
    void receive_whenSignatureIsInvalid_thenUnauthorizedAndNothingIsStored() throws Exception {
        mvc.perform(post("/webhooks/pagos").contentType(MediaType.APPLICATION_JSON).content(BODY)
                        .header("X-Signature", "sha256=00").header("X-Timestamp", TS).header("X-Event-Id", "evt_1"))
                .andExpect(status().isUnauthorized());

        verify(inbox, never()).accept(any(), any(), any());
    }

    @Test
    void receive_whenProviderIsUnknown_thenNotFound() throws Exception {
        mvc.perform(post("/webhooks/otro").contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isNotFound());
    }

    @Test
    void receive_whenEventIdHeaderIsMissing_thenBadRequestAfterTheSignatureIsChecked() throws Exception {
        mvc.perform(post("/webhooks/pagos").contentType(MediaType.APPLICATION_JSON).content(BODY)
                        .header("X-Signature", sign(BODY)).header("X-Timestamp", TS))
                .andExpect(status().isBadRequest());

        verify(inbox, never()).accept(any(), any(), any());
    }
}
