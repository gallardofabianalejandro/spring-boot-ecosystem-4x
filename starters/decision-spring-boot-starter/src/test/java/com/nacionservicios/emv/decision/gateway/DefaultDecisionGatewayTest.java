package com.nacionservicios.emv.decision.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.nacionservicios.emv.ai.redaction.RedactionService;
import com.nacionservicios.emv.decision.model.Answer;
import com.nacionservicios.emv.decision.model.DecisionResult;
import com.nacionservicios.emv.decision.model.Question;
import com.nacionservicios.emv.decision.provider.DecisionProvider;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

class DefaultDecisionGatewayTest {

    static class StubProvider implements DecisionProvider {
        final boolean external;
        final List<Map<String, Object>> seenStates = new ArrayList<>();
        Supplier<Map<String, Answer>> answers;

        StubProvider(boolean external, Supplier<Map<String, Answer>> answers) {
            this.external = external;
            this.answers = answers;
        }

        @Override
        public String name() {
            return external ? "stub-external" : "rules";
        }

        @Override
        public boolean external() {
            return external;
        }

        @Override
        public DecisionResult decide(Map<String, Object> state, Map<String, Question> questions) {
            seenStates.add(state);
            return new DecisionResult(answers.get(), name(), "m");
        }
    }

    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final Map<String, Question> questions = Map.of("team", new Question.Choice("?", Map.of("billing", "x")));

    private DefaultDecisionGateway gateway(StubProvider primary, StubProvider fallback, List<String> allowed, double minConfidence) {
        return new DefaultDecisionGateway(primary, fallback, allowed, minConfidence, new RedactionService(), registry);
    }

    private static Map<String, Answer> choice(double confidence) {
        return Map.of("team", new Answer.Choice("billing", confidence, Map.of("billing", confidence)));
    }

    @Test
    void decide_whenExternalProvider_thenOnlyAllowedFieldsAreSent() {
        var primary = new StubProvider(true, () -> choice(0.9));
        var gw = gateway(primary, new StubProvider(false, () -> Map.of()), List.of("message"), 0.0);

        var state = new LinkedHashMap<String, Object>();
        state.put("message", "hola");
        state.put("cardNumber", "4111111111111111");
        state.put("customerName", "Juan");
        gw.decide(state, questions);

        assertThat(primary.seenStates.getFirst()).containsOnlyKeys("message");
    }

    @Test
    void decide_whenExternalProvider_thenStringsAreRedactedIncludingNested() {
        var primary = new StubProvider(true, () -> choice(0.9));
        var gw = gateway(primary, new StubProvider(false, () -> Map.of()), List.of("message", "detail"), 0.0);

        gw.decide(Map.of("message", "tarjeta 4111 1111 1111 1111", "detail", Map.of("mail", "a@b.com")), questions);

        var sent = primary.seenStates.getFirst().toString();
        assertThat(sent).doesNotContain("4111").doesNotContain("a@b.com").contains("[PAN]", "[EMAIL]");
    }

    @Test
    void decide_whenLocalProvider_thenStateIsNotFilteredNorRedacted() {
        var primary = new StubProvider(false, () -> choice(0.9));
        var gw = gateway(primary, primary, List.of(), 0.0);

        gw.decide(Map.of("cardNumber", "4111111111111111"), questions);

        assertThat(primary.seenStates.getFirst()).containsEntry("cardNumber", "4111111111111111");
    }

    @Test
    void decide_whenStateIsString_thenWrappedUnderTextKey() {
        var primary = new StubProvider(true, () -> choice(0.9));
        var gw = gateway(primary, new StubProvider(false, () -> Map.of()), List.of("text"), 0.0);

        gw.decide("stripe roto", questions);

        assertThat(primary.seenStates.getFirst()).containsEntry("text", "stripe roto");
    }

    @Test
    void decide_whenConfidenceBelowMinimum_thenUndecided() {
        var primary = new StubProvider(false, () -> choice(0.4));
        var gw = gateway(primary, primary, List.of(), 0.7);

        assertThat(gw.decide(Map.of(), questions).answers().get("team")).isInstanceOf(Answer.Undecided.class);
    }

    @Test
    void decide_whenNoulNotDecisive_thenUndecided() {
        var primary = new StubProvider(false, () -> Map.of("urgent", new Answer.Noul(0.55)));
        var gw = gateway(primary, primary, List.of(), 0.7);

        var result = gw.decide(Map.of(), Map.of("urgent", new Question.Noul("?")));

        assertThat(result.answers().get("urgent")).isInstanceOf(Answer.Undecided.class);
    }

    @Test
    void decide_whenConfidenceAtOrAboveMinimum_thenKept() {
        var primary = new StubProvider(false, () -> choice(0.7));
        var gw = gateway(primary, primary, List.of(), 0.7);

        assertThat(gw.decide(Map.of(), questions).answers().get("team")).isInstanceOf(Answer.Choice.class);
    }

    @Test
    void decide_whenPrimaryThrows_thenFallsBackToRules() {
        var primary = new StubProvider(true, () -> {
            throw new IllegalStateException("caido");
        });
        var fallback = new StubProvider(false, () -> choice(1.0));
        var gw = gateway(primary, fallback, List.of("message"), 0.0);

        var result = gw.decide(Map.of("message", "x"), questions);

        assertThat(result.provider()).isEqualTo("rules(fallback)");
        assertThat(result.answers().get("team")).isInstanceOf(Answer.Choice.class);
        assertThat(registry.get("decision.fallback").counter().count()).isEqualTo(1);
    }

    @Test
    void decide_recordsDurationAndAnswerMetrics() {
        var primary = new StubProvider(false, () -> choice(0.9));
        gateway(primary, primary, List.of(), 0.0).decide(Map.of(), questions);

        assertThat(registry.get("decision.duration").timer().count()).isEqualTo(1);
        assertThat(registry.get("decision.answers").tag("type", "choice").counter().count()).isEqualTo(1);
    }
}
