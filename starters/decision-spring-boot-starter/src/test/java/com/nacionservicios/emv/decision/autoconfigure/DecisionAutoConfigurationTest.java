package com.nacionservicios.emv.decision.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import com.nacionservicios.emv.ai.gateway.AiGateway;
import com.nacionservicios.emv.ai.gateway.AiResponse;
import com.nacionservicios.emv.decision.gateway.DecisionGateway;
import com.nacionservicios.emv.decision.gateway.DefaultDecisionGateway;
import com.nacionservicios.emv.decision.model.Answer;
import com.nacionservicios.emv.decision.model.Question;
import com.nacionservicios.emv.decision.provider.DecisionRule;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class DecisionAutoConfigurationTest {

    private final ApplicationContextRunner runner =
            new ApplicationContextRunner().withConfiguration(AutoConfigurations.of(DecisionAutoConfiguration.class));

    private static final DecisionRule URGENT_RULE = new DecisionRule() {
        @Override
        public String question() {
            return "urgent";
        }

        @Override
        public Optional<Answer> evaluate(Map<String, Object> state) {
            return Optional.of(new Answer.Noul(String.valueOf(state.get("text")).contains("caido") ? 1.0 : 0.0));
        }
    };

    @Test
    void context_whenDefaults_thenRulesProviderAndGateway() {
        runner.withBean(DecisionRule.class, () -> URGENT_RULE).run(ctx -> {
            assertThat(ctx).hasSingleBean(DecisionGateway.class);
            var result = ctx.getBean(DecisionGateway.class).decide("sistema caido", Map.of("urgent", new Question.Noul("?")));
            assertThat(result.answers().get("urgent")).isEqualTo(new Answer.Noul(1.0));
            assertThat(result.provider()).isEqualTo("rules");
        });
    }

    @Test
    void context_whenDisabled_thenNoGateway() {
        runner.withPropertyValues("app.infra.decision.enabled=false")
                .run(ctx -> assertThat(ctx).doesNotHaveBean(DecisionGateway.class));
    }

    @Test
    void context_whenCustomGateway_thenRespected() {
        runner.withBean(DecisionGateway.class, () -> (state, q) -> null)
                .run(ctx -> assertThat(ctx.getBean(DecisionGateway.class)).isNotInstanceOf(DefaultDecisionGateway.class));
    }

    @Test
    void context_whenLlmProviderWithAiGatewayAndAllowedFields_thenStarts() {
        runner.withBean(AiGateway.class, () -> (system, user) -> new AiResponse("{}", 0, 0, "m"))
                .withPropertyValues("app.infra.decision.provider=llm", "app.infra.decision.allowed-fields=text")
                .run(ctx -> assertThat(ctx).hasSingleBean(DecisionGateway.class).hasNotFailed());
    }

    @Test
    void context_whenLlmProviderWithoutAllowedFields_thenFailsToStart() {
        runner.withBean(AiGateway.class, () -> (system, user) -> new AiResponse("{}", 0, 0, "m"))
                .withPropertyValues("app.infra.decision.provider=llm")
                .run(ctx -> {
                    assertThat(ctx).hasFailed();
                    assertThat(ctx.getStartupFailure()).hasStackTraceContaining("allowed-fields");
                });
    }

    @Test
    void context_whenLlmProviderWithoutAiGateway_thenFailsToStart() {
        runner.withPropertyValues("app.infra.decision.provider=llm", "app.infra.decision.allowed-fields=text")
                .run(ctx -> assertThat(ctx).hasFailed());
    }

    @Test
    void context_whenJevWithoutApiKey_thenFailsToStart() {
        runner.withPropertyValues("app.infra.decision.provider=jev", "app.infra.decision.allowed-fields=text")
                .run(ctx -> {
                    assertThat(ctx).hasFailed();
                    assertThat(ctx.getStartupFailure()).hasStackTraceContaining("api-key");
                });
    }

    @Test
    void context_whenJevWithKeyAndAllowedFields_thenStartsWithoutCallingTheApi() {
        runner.withPropertyValues(
                        "app.infra.decision.provider=jev",
                        "app.infra.decision.allowed-fields=text",
                        "app.infra.decision.jev.api-key=k")
                .run(ctx -> assertThat(ctx).hasSingleBean(DecisionGateway.class).hasNotFailed());
    }

    @Test
    void context_whenUnknownProvider_thenFailsToStart() {
        runner.withPropertyValues("app.infra.decision.provider=magia").run(ctx -> assertThat(ctx).hasFailed());
    }

    @Test
    void properties_whenDefaults_thenRulesAndSafeJev() {
        runner.run(ctx -> {
            var p = ctx.getBean(DecisionPlatformProperties.class);
            assertThat(p.provider()).isEqualTo("rules");
            assertThat(p.minConfidence()).isZero();
            assertThat(p.allowedFields()).isEmpty();
            assertThat(p.jev().baseUrl()).isEqualTo("https://api.typesafe.ai");
            assertThat(p.jev().model()).isEqualTo("jev-latest");
            assertThat(p.jev().timeout().toSeconds()).isEqualTo(2);
            assertThat(p.toString()).doesNotContain("api-key=k");
        });
    }
}
