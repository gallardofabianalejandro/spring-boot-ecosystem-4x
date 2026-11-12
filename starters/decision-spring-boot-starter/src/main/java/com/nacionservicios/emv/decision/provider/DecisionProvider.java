package com.nacionservicios.emv.decision.provider;

import com.nacionservicios.emv.decision.model.DecisionResult;
import com.nacionservicios.emv.decision.model.Question;
import java.util.Map;

public interface DecisionProvider {

    String name();

    /** Un proveedor externo envia el estado fuera del proceso: exige allowlist y redaccion. */
    boolean external();

    DecisionResult decide(Map<String, Object> state, Map<String, Question> questions);
}
