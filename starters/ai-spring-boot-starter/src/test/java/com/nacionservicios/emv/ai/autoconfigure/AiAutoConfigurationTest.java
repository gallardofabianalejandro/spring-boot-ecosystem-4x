package com.nacionservicios.emv.ai.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import com.nacionservicios.emv.ai.gateway.AiGateway;
import com.nacionservicios.emv.ai.gateway.AiResponse;
import com.nacionservicios.emv.ai.gateway.FakeChatModel;
import com.nacionservicios.emv.ai.gateway.SpringAiGateway;
import com.nacionservicios.emv.ai.redaction.RedactionService;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

class AiAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(AiAutoConfiguration.class))
            .withUserConfiguration(FakeProvider.class);

    @Configuration(proxyBeanMethods = false)
    static class FakeProvider {
        @Bean
        ChatClient.Builder chatClientBuilder() {
            return ChatClient.builder(FakeChatModel.replying("hola"));
        }
    }

    static class MarkerGateway implements AiGateway {
        @Override
        public AiResponse ask(String system, String user) {
            return new AiResponse("custom", 0, 0, "marker");
        }
    }

    @Test
    void context_whenChatClientBuilderPresent_thenGatewayAndRedactionRegistered() {
        runner.run(ctx -> {
            assertThat(ctx).hasSingleBean(AiGateway.class);
            assertThat(ctx.getBean(AiGateway.class)).isInstanceOf(SpringAiGateway.class);
            assertThat(ctx).hasSingleBean(RedactionService.class);
            assertThat(ctx.getBean(AiGateway.class).ask("hola").text()).isEqualTo("hola");
        });
    }

    @Test
    void context_whenDisabled_thenNoBeans() {
        runner.withPropertyValues("app.infra.ai.enabled=false").run(ctx -> {
            assertThat(ctx).doesNotHaveBean(AiGateway.class);
            assertThat(ctx).doesNotHaveBean(RedactionService.class);
        });
    }

    @Test
    void context_whenNoChatClientBuilder_thenNoGateway() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(AiAutoConfiguration.class))
                .run(ctx -> assertThat(ctx).doesNotHaveBean(AiGateway.class));
    }

    @Test
    void context_whenCustomGateway_thenRespected() {
        runner.withBean(AiGateway.class, MarkerGateway::new).run(ctx -> {
            assertThat(ctx).hasSingleBean(AiGateway.class);
            assertThat(ctx.getBean(AiGateway.class)).isInstanceOf(MarkerGateway.class);
        });
    }

    @Test
    void properties_whenDefaults_thenAnthropicAndRedactionOn() {
        runner.run(ctx -> {
            var props = ctx.getBean(AiPlatformProperties.class);
            assertThat(props.provider()).isEqualTo("anthropic");
            assertThat(props.maxTokens()).isEqualTo(1024);
            assertThat(props.redaction().enabled()).isTrue();
            assertThat(props.retry().maxAttempts()).isEqualTo(3);
        });
    }
}
