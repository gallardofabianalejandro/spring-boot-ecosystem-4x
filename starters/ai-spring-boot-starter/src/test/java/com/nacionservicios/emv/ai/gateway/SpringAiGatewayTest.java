package com.nacionservicios.emv.ai.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nacionservicios.emv.ai.autoconfigure.AiPlatformProperties;
import com.nacionservicios.emv.ai.redaction.RedactionService;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;

class SpringAiGatewayTest {

    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();

    private AiPlatformProperties props(boolean redaction) {
        return new AiPlatformProperties(
                true,
                "anthropic",
                256,
                0.1,
                null,
                false,
                new AiPlatformProperties.Redaction(redaction),
                new AiPlatformProperties.Retry(3, Duration.ofMillis(1)));
    }

    private SpringAiGateway gateway(FakeChatModel model, boolean redaction) {
        return new SpringAiGateway(ChatClient.builder(model), new RedactionService(), props(redaction), registry);
    }

    private static HttpClientErrorException http(HttpStatus status) {
        return HttpClientErrorException.create(
                status, status.name(), HttpHeaders.EMPTY, new byte[0], StandardCharsets.UTF_8);
    }

    @Test
    void ask_whenSuccess_thenReturnsTextTokensAndRecordsMetrics() {
        var model = FakeChatModel.replying("hola");
        var response = gateway(model, true).ask("sos un asistente", "decime algo");

        assertThat(response.text()).isEqualTo("hola");
        assertThat(response.inputTokens()).isEqualTo(10);
        assertThat(response.outputTokens()).isEqualTo(5);
        assertThat(response.model()).isEqualTo("fake-model");
        assertThat(registry.get("ai.chat.duration").timer().count()).isEqualTo(1);
        assertThat(registry.get("ai.tokens").tag("type", "input").counter().count())
                .isEqualTo(10);
        assertThat(registry.get("ai.tokens").tag("type", "output").counter().count())
                .isEqualTo(5);
    }

    @Test
    void ask_whenPromptHasPan_thenProviderNeverReceivesIt() {
        var model = FakeChatModel.replying("ok");
        gateway(model, true).ask(null, "cliente con tarjeta 4111 1111 1111 1111 y mail a@b.com");

        String sent = model.prompts.getFirst().getContents();
        assertThat(sent).doesNotContain("4111").doesNotContain("a@b.com").contains("[PAN]", "[EMAIL]");
    }

    @Test
    void ask_whenRedactionDisabled_thenPromptSentAsIs() {
        var model = FakeChatModel.replying("ok");
        gateway(model, false).ask(null, "mail a@b.com");

        assertThat(model.prompts.getFirst().getContents()).contains("a@b.com");
    }

    @Test
    void ask_when429ThenSuccess_thenRetried() {
        var tooMany = http(HttpStatus.TOO_MANY_REQUESTS);
        var model = new FakeChatModel(call -> call < 3 ? tooMany : "recuperado");

        assertThat(gateway(model, true).ask(null, "x").text()).isEqualTo("recuperado");
        assertThat(model.prompts).hasSize(3);
    }

    @Test
    void ask_when400_thenNoRetryAndWrapped() {
        var bad = http(HttpStatus.BAD_REQUEST);
        var model = new FakeChatModel(call -> bad);

        assertThatThrownBy(() -> gateway(model, true).ask(null, "x")).isInstanceOf(AiGatewayException.class);
        assertThat(model.prompts).hasSize(1);
    }

    @Test
    void ask_whenAlwaysFailsRetryable_thenGivesUpAfterMaxAttempts() {
        var boom = http(HttpStatus.TOO_MANY_REQUESTS);
        var model = new FakeChatModel(call -> boom);

        assertThatThrownBy(() -> gateway(model, true).ask(null, "x")).isInstanceOf(AiGatewayException.class);
        assertThat(model.prompts).hasSize(3);
    }
}
