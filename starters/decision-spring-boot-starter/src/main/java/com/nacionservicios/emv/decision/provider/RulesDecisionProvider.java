package com.nacionservicios.emv.decision.provider;

import com.nacionservicios.emv.decision.model.Answer;
import com.nacionservicios.emv.decision.model.DecisionResult;
import com.nacionservicios.emv.decision.model.Question;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Proveedor determinista y sin red: default, fallback y modo de pruebas. */
public class RulesDecisionProvider implements DecisionProvider {

    private final Map<String, DecisionRule> rules = new LinkedHashMap<>();

    public RulesDecisionProvider(List<DecisionRule> rules) {
        rules.forEach(r -> this.rules.putIfAbsent(r.question(), r));
    }

    @Override
    public String name() {
        return "rules";
    }

    @Override
    public boolean external() {
        return false;
    }

    @Override
    public DecisionResult decide(Map<String, Object> state, Map<String, Question> questions) {
        var answers = new LinkedHashMap<String, Answer>();
        questions.forEach((name, question) -> answers.put(
                name,
                java.util.Optional.ofNullable(rules.get(name))
                        .flatMap(r -> r.evaluate(state))
                        .orElseGet(() -> new Answer.Undecided("sin regla para '" + name + "'"))));
        return new DecisionResult(answers, name(), "rules");
    }
}
