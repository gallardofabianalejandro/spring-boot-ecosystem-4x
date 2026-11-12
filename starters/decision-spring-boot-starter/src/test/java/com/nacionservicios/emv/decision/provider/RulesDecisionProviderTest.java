package com.nacionservicios.emv.decision.provider;

import static org.assertj.core.api.Assertions.assertThat;

import com.nacionservicios.emv.decision.model.Answer;
import com.nacionservicios.emv.decision.model.Question;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class RulesDecisionProviderTest {

    private static DecisionRule rule(String question, Answer answer) {
        return new DecisionRule() {
            @Override
            public String question() {
                return question;
            }

            @Override
            public Optional<Answer> evaluate(Map<String, Object> state) {
                return Optional.of(answer);
            }
        };
    }

    @Test
    void decide_whenRuleExists_thenItsAnswerIsReturned() {
        var provider = new RulesDecisionProvider(List.of(rule("team", new Answer.Choice("billing", 1.0, Map.of("billing", 1.0)))));

        var result = provider.decide(Map.of("text", "x"), Map.of("team", new Question.Choice("equipo?", Map.of("billing", "pagos"))));

        assertThat(result.answers().get("team")).isEqualTo(new Answer.Choice("billing", 1.0, Map.of("billing", 1.0)));
        assertThat(result.provider()).isEqualTo("rules");
    }

    @Test
    void decide_whenNoRuleForQuestion_thenUndecided() {
        var provider = new RulesDecisionProvider(List.of());

        var result = provider.decide(Map.of(), Map.of("urgent", new Question.Noul("urgente?")));

        assertThat(result.answers().get("urgent")).isInstanceOf(Answer.Undecided.class);
    }

    @Test
    void decide_whenRuleReturnsEmpty_thenUndecided() {
        var empty = new DecisionRule() {
            @Override
            public String question() {
                return "urgent";
            }

            @Override
            public Optional<Answer> evaluate(Map<String, Object> state) {
                return Optional.empty();
            }
        };
        var result = new RulesDecisionProvider(List.of(empty)).decide(Map.of(), Map.of("urgent", new Question.Noul("?")));

        assertThat(result.answers().get("urgent")).isInstanceOf(Answer.Undecided.class);
    }

    @Test
    void isExternal_thenFalse() {
        assertThat(new RulesDecisionProvider(List.of()).external()).isFalse();
    }
}
