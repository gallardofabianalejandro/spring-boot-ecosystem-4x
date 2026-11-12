package com.nacionservicios.emv.decision.provider;

import static org.assertj.core.api.Assertions.assertThat;

import com.nacionservicios.emv.ai.gateway.AiGateway;
import com.nacionservicios.emv.ai.gateway.AiResponse;
import com.nacionservicios.emv.decision.model.Answer;
import com.nacionservicios.emv.decision.model.Question;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class LlmDecisionProviderTest {

    private final List<String> prompts = new ArrayList<>();

    private LlmDecisionProvider providerReplying(String json) {
        AiGateway gateway = (system, user) -> {
            prompts.add(user);
            return new AiResponse(json, 1, 1, "fake");
        };
        return new LlmDecisionProvider(gateway);
    }

    private static Map<String, Question> questions() {
        var q = new LinkedHashMap<String, Question>();
        q.put("urgent", new Question.Noul("urgente?"));
        q.put("team", new Question.Choice("equipo?", Map.of("billing", "pagos", "support", "otros")));
        q.put("severity", new Question.Score("severidad?", List.of("baja", "media", "alta")));
        return q;
    }

    @Test
    void decide_whenValidJson_thenTypedAnswers() {
        var json = """
                {"urgent":{"probability":0.9},
                 "team":{"choice":"billing","confidence":0.8},
                 "severity":{"score":1.5,"confidence":0.7}}""";

        var result = providerReplying(json).decide(Map.of("text", "stripe roto"), questions());

        assertThat(result.answers().get("urgent")).isEqualTo(new Answer.Noul(0.9));
        assertThat(result.answers().get("team")).isEqualTo(new Answer.Choice("billing", 0.8, Map.of("billing", 0.8)));
        assertThat(result.answers().get("severity")).isEqualTo(new Answer.Score(1.5, 0.7, Map.of()));
        assertThat(prompts.getFirst()).contains("stripe roto", "urgente?", "billing");
    }

    @Test
    void decide_whenJsonWrappedInCodeFence_thenStillParsed() {
        var json = "```json\n{\"urgent\":{\"probability\":0.2}}\n```";
        var result = providerReplying(json).decide(Map.of(), Map.of("urgent", new Question.Noul("?")));

        assertThat(result.answers().get("urgent")).isEqualTo(new Answer.Noul(0.2));
    }

    @Test
    void decide_whenChoiceNotInOptions_thenUndecided() {
        var json = "{\"team\":{\"choice\":\"inventado\",\"confidence\":0.9}}";
        var result = providerReplying(json).decide(Map.of(), Map.of("team", new Question.Choice("?", Map.of("billing", "x"))));

        assertThat(result.answers().get("team")).isInstanceOf(Answer.Undecided.class);
    }

    @Test
    void decide_whenOutOfRangeValues_thenUndecided() {
        var json = "{\"urgent\":{\"probability\":7},\"severity\":{\"score\":9,\"confidence\":0.5}}";
        var q = new LinkedHashMap<String, Question>();
        q.put("urgent", new Question.Noul("?"));
        q.put("severity", new Question.Score("?", List.of("a", "b")));
        var result = providerReplying(json).decide(Map.of(), q);

        assertThat(result.answers().get("urgent")).isInstanceOf(Answer.Undecided.class);
        assertThat(result.answers().get("severity")).isInstanceOf(Answer.Undecided.class);
    }

    @Test
    void decide_whenGarbage_thenAllUndecided() {
        var result = providerReplying("no se").decide(Map.of(), questions());

        assertThat(result.answers().values()).allMatch(a -> a instanceof Answer.Undecided);
        assertThat(result.answers()).containsOnlyKeys("urgent", "team", "severity");
    }

    @Test
    void decide_whenQuestionMissingInJson_thenThatOneUndecided() {
        var result = providerReplying("{\"urgent\":{\"probability\":0.5}}").decide(Map.of(), questions());

        assertThat(result.answers().get("urgent")).isEqualTo(new Answer.Noul(0.5));
        assertThat(result.answers().get("team")).isInstanceOf(Answer.Undecided.class);
    }

    @Test
    void isExternal_thenTrue() {
        assertThat(providerReplying("{}").external()).isTrue();
    }
}
