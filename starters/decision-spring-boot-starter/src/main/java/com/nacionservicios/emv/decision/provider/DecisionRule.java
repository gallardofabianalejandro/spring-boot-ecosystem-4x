package com.nacionservicios.emv.decision.provider;

import com.nacionservicios.emv.decision.model.Answer;
import java.util.Map;
import java.util.Optional;

/** Regla determinista para una pregunta, registrada como bean. Vacio = sin decision. */
public interface DecisionRule {

    String question();

    Optional<Answer> evaluate(Map<String, Object> state);
}
