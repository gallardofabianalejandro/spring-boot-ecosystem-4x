package com.nacionservicios.emv.decision.provider;

import com.nacionservicios.emv.decision.model.Answer;
import com.nacionservicios.emv.decision.model.DecisionResult;
import com.nacionservicios.emv.decision.model.Question;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Cliente de TypeSafe Jev (POST /v1/systemone). Contrato verificado contra el repo comunitario
 * danvega/jev-spring-boot-starter y docs.typesafe.ai (ADR-005). Hace UN intento: sin retry automatico.
 */
public class JevDecisionProvider implements DecisionProvider {

    private final RestClient client;
    private final String model;
    private final JsonMapper mapper = JsonMapper.builder().build();

    public JevDecisionProvider(String baseUrl, String apiKey, String model, Duration timeout) {
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(timeout).build());
        factory.setReadTimeout(timeout);
        this.client = RestClient.builder()
                .baseUrl(baseUrl.replaceAll("/+$", ""))
                .requestFactory(factory)
                .defaultHeaders(h -> h.setBearerAuth(apiKey.trim()))
                .build();
        this.model = model;
    }

    @Override
    public String name() {
        return "jev";
    }

    @Override
    public boolean external() {
        return true;
    }

    @Override
    public DecisionResult decide(Map<String, Object> state, Map<String, Question> questions) {
        var body = new LinkedHashMap<String, Object>();
        body.put("state", state);
        body.put("questions", toRequestQuestions(questions));
        body.put("model", model);

        String raw = client.post()
                .uri("/v1/systemone")
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(String.class);
        JsonNode root = mapper.readTree(raw == null ? "" : raw);
        JsonNode answersNode = root.path("answers");

        var answers = new LinkedHashMap<String, Answer>();
        for (var entry : questions.entrySet()) {
            JsonNode node = answersNode.get(entry.getKey());
            if (node == null) {
                throw new IllegalStateException("Jev no devolvio respuesta para '" + entry.getKey() + "'");
            }
            answers.put(entry.getKey(), parse(entry.getKey(), entry.getValue(), node));
        }
        return new DecisionResult(answers, name(), root.path("model").asString(model));
    }

    private static Map<String, Object> toRequestQuestions(Map<String, Question> questions) {
        var out = new LinkedHashMap<String, Object>();
        questions.forEach((name, q) -> {
            var m = new LinkedHashMap<String, Object>();
            m.put("instructions", q.instructions());
            switch (q) {
                case Question.Noul n -> m.put("type", "noul");
                case Question.Choice c -> {
                    m.put("type", "choice");
                    m.put("criteria", c.options());
                }
                case Question.Score s -> {
                    m.put("type", "score");
                    m.put("criteria", s.levels());
                }
            }
            out.put(name, m);
        });
        return out;
    }

    private Answer parse(String name, Question question, JsonNode node) {
        String type = node.path("type").asString("");
        return switch (question) {
            case Question.Noul n -> {
                expect(name, "noul", type);
                yield new Answer.Noul(unit(name, node, "noul"));
            }
            case Question.Choice c -> {
                expect(name, "choice", type);
                String choice = node.path("choice").asString("");
                if (!c.options().containsKey(choice)) {
                    throw new IllegalStateException("Jev devolvio una opcion fuera de las pedidas para '" + name + "'");
                }
                yield new Answer.Choice(choice, unit(name, node, "confidence"), probabilities(node));
            }
            case Question.Score s -> {
                expect(name, "score", type);
                JsonNode score = node.get("score");
                if (score == null || !score.isNumber()) {
                    throw new IllegalStateException("Jev devolvio un score invalido para '" + name + "'");
                }
                yield new Answer.Score(score.asDouble(), unit(name, node, "confidence"), probabilities(node));
            }
        };
    }

    private static void expect(String name, String expected, String actual) {
        if (!expected.equals(actual)) {
            throw new IllegalStateException(
                    "Jev devolvio tipo '" + actual + "' para '" + name + "' y se esperaba '" + expected + "'");
        }
    }

    private static double unit(String name, JsonNode node, String field) {
        JsonNode v = node.get(field);
        if (v == null || !v.isNumber() || v.asDouble() < 0 || v.asDouble() > 1) {
            throw new IllegalStateException("Jev devolvio '" + field + "' invalido para '" + name + "'");
        }
        return v.asDouble();
    }

    private static Map<String, Double> probabilities(JsonNode node) {
        var out = new LinkedHashMap<String, Double>();
        JsonNode p = node.path("probabilities");
        if (p.isObject()) {
            p.properties().forEach(e -> out.put(e.getKey(), e.getValue().asDouble()));
        }
        return Map.copyOf(out);
    }
}
