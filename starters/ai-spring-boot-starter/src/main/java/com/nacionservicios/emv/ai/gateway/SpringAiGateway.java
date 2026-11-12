package com.nacionservicios.emv.ai.gateway;

import com.nacionservicios.emv.ai.autoconfigure.AiPlatformProperties;
import com.nacionservicios.emv.ai.redaction.RedactionService;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;

/** AiGateway sobre ChatClient: redaccion, retry (429/5xx), circuit breaker y metricas. */
public class SpringAiGateway implements AiGateway {

    private static final Logger log = LoggerFactory.getLogger(SpringAiGateway.class);

    private final ChatClient client;
    private final RedactionService redaction;
    private final AiPlatformProperties props;
    private final MeterRegistry registry;
    private final Retry retry;
    private final CircuitBreaker circuitBreaker;

    public SpringAiGateway(
            ChatClient.Builder builder,
            RedactionService redaction,
            AiPlatformProperties props,
            MeterRegistry registry) {
        this.client = builder.build();
        this.redaction = redaction;
        this.props = props;
        this.registry = registry;
        this.retry = Retry.of(
                "ai-gateway",
                RetryConfig.custom()
                        .maxAttempts(props.retry().maxAttempts())
                        .waitDuration(props.retry().backoff())
                        .retryOnException(AiRetryPolicy::isRetryable)
                        .build());
        this.circuitBreaker = CircuitBreaker.of(
                "ai-gateway",
                CircuitBreakerConfig.custom()
                        .recordException(AiRetryPolicy::isRetryable)
                        .build());
    }

    @Override
    public AiResponse ask(String systemPrompt, String userPrompt) {
        String user = props.redaction().enabled() ? redaction.redact(userPrompt) : userPrompt;
        String system = systemPrompt != null ? systemPrompt : props.systemPrompt();
        Supplier<ChatResponse> call = () -> call(system, user);
        Supplier<ChatResponse> decorated = Retry.decorateSupplier(retry, CircuitBreaker.decorateSupplier(circuitBreaker, call));

        Timer.Sample sample = registry != null ? Timer.start(registry) : null;
        String outcome = "error";
        try {
            ChatResponse response = decorated.get();
            outcome = "success";
            return toAiResponse(response);
        } catch (RuntimeException e) {
            throw new AiGatewayException("Fallo la llamada al modelo (" + e.getClass().getSimpleName() + ")", e);
        } finally {
            if (sample != null) {
                sample.stop(registry.timer("ai.chat.duration", "provider", props.provider(), "outcome", outcome));
            }
        }
    }

    private ChatResponse call(String system, String user) {
        var spec = client.prompt()
                .options(ChatOptions.builder().maxTokens(props.maxTokens()).temperature(props.temperature()));
        if (system != null && !system.isBlank()) {
            spec = spec.system(system);
        }
        return spec.user(user).call().chatResponse();
    }

    private AiResponse toAiResponse(ChatResponse response) {
        String text = response.getResult() != null ? response.getResult().getOutput().getText() : "";
        var metadata = response.getMetadata();
        int in = metadata.getUsage() != null && metadata.getUsage().getPromptTokens() != null
                ? metadata.getUsage().getPromptTokens()
                : 0;
        int out = metadata.getUsage() != null && metadata.getUsage().getCompletionTokens() != null
                ? metadata.getUsage().getCompletionTokens()
                : 0;
        String model = metadata.getModel();
        if (registry != null) {
            registry.counter("ai.tokens", "type", "input").increment(in);
            registry.counter("ai.tokens", "type", "output").increment(out);
        }
        MDC.put("aiModel", String.valueOf(model));
        try {
            log.debug("Llamada al modelo completada: tokens in={} out={}", in, out);
        } finally {
            MDC.remove("aiModel");
        }
        return new AiResponse(text, in, out, model);
    }
}
