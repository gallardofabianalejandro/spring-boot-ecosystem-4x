package com.nacionservicios.emv.decision.gateway;

import com.nacionservicios.emv.ai.redaction.RedactionService;
import com.nacionservicios.emv.decision.model.Answer;
import com.nacionservicios.emv.decision.model.DecisionResult;
import com.nacionservicios.emv.decision.model.Question;
import com.nacionservicios.emv.decision.provider.DecisionProvider;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** Allowlist y redaccion para proveedores externos, umbral de confianza, fallback a reglas y metricas. */
public class DefaultDecisionGateway implements DecisionGateway {

    private static final Logger log = LoggerFactory.getLogger(DefaultDecisionGateway.class);

    private final DecisionProvider primary;
    private final DecisionProvider fallback;
    private final List<String> allowedFields;
    private final double minConfidence;
    private final RedactionService redaction;
    private final MeterRegistry registry;
    private final JsonMapper mapper = JsonMapper.builder().build();

    public DefaultDecisionGateway(
            DecisionProvider primary,
            DecisionProvider fallback,
            List<String> allowedFields,
            double minConfidence,
            RedactionService redaction,
            MeterRegistry registry) {
        this.primary = primary;
        this.fallback = fallback;
        this.allowedFields = List.copyOf(allowedFields);
        this.minConfidence = minConfidence;
        this.redaction = redaction;
        this.registry = registry;
    }

    @Override
    public DecisionResult decide(Object state, Map<String, Question> questions) {
        Map<String, Object> normalized = normalize(state);
        Timer.Sample sample = registry != null ? Timer.start(registry) : null;
        DecisionResult result;
        String outcome = "ok";
        try {
            try {
                result = primary.decide(primary.external() ? sanitize(normalized) : normalized, questions);
            } catch (RuntimeException e) {
                if (primary == fallback) {
                    throw e;
                }
                outcome = "fallback";
                log.warn("Proveedor de decision '{}' fallo ({}); se usa 'rules'", primary.name(), e.getClass().getSimpleName());
                count("decision.fallback");
                var fb = fallback.decide(normalized, questions);
                result = new DecisionResult(fb.answers(), "rules(fallback)", fb.model());
            }
        } finally {
            if (sample != null) {
                sample.stop(registry.timer("decision.duration", "provider", primary.name(), "outcome", outcome));
            }
        }
        var applied = applyMinConfidence(result);
        applied.answers().values().forEach(a -> count("decision.answers", "type", Answer.typeOf(a)));
        return applied;
    }

    private Map<String, Object> normalize(Object state) {
        if (state == null) {
            return Map.of();
        }
        if (state instanceof String text) {
            return Map.of("text", text);
        }
        if (state instanceof Map<?, ?> map) {
            var out = new LinkedHashMap<String, Object>();
            map.forEach((k, v) -> out.put(String.valueOf(k), v));
            return out;
        }
        return mapper.convertValue(state, new TypeReference<LinkedHashMap<String, Object>>() {});
    }

    private Map<String, Object> sanitize(Map<String, Object> state) {
        var out = new LinkedHashMap<String, Object>();
        state.forEach((k, v) -> {
            if (allowedFields.contains(k)) {
                out.put(k, redactValue(v));
            }
        });
        return out;
    }

    private Object redactValue(Object value) {
        if (value instanceof String s) {
            return redaction.redact(s);
        }
        if (value instanceof Map<?, ?> map) {
            var out = new LinkedHashMap<String, Object>();
            map.forEach((k, v) -> out.put(String.valueOf(k), redactValue(v)));
            return out;
        }
        if (value instanceof Iterable<?> items) {
            var out = new ArrayList<Object>();
            items.forEach(i -> out.add(redactValue(i)));
            return out;
        }
        return value;
    }

    private DecisionResult applyMinConfidence(DecisionResult result) {
        if (minConfidence <= 0) {
            return result;
        }
        var answers = new LinkedHashMap<String, Answer>();
        result.answers().forEach((name, a) -> answers.put(name, switch (a) {
            case Answer.Noul n -> Math.max(n.probability(), 1 - n.probability()) < minConfidence
                    ? undecided(Math.max(n.probability(), 1 - n.probability())) : a;
            case Answer.Choice c -> c.confidence() < minConfidence ? undecided(c.confidence()) : a;
            case Answer.Score s -> s.confidence() < minConfidence ? undecided(s.confidence()) : a;
            case Answer.Undecided u -> a;
        }));
        return new DecisionResult(answers, result.provider(), result.model());
    }

    private Answer undecided(double confidence) {
        return new Answer.Undecided("confianza " + confidence + " menor al minimo " + minConfidence);
    }

    private void count(String name, String... tags) {
        if (registry != null) {
            registry.counter(name, tags).increment();
        }
    }
}
