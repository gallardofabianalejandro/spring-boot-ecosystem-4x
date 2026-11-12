package com.nacionservicios.emv.decision.gateway;

import com.nacionservicios.emv.decision.model.DecisionResult;
import com.nacionservicios.emv.decision.model.Question;
import java.util.Map;

/**
 * Puerto de decisiones tipadas. La salida NUNCA debe disparar sola una accion de alto impacto (mover dinero,
 * cambiar estado de conciliacion): exige regla determinista o revision humana (ADR-005).
 */
@FunctionalInterface
public interface DecisionGateway {

    /** {@code state}: Map, String (se envuelve bajo la clave {@code text}) u objeto convertible a JSON. */
    DecisionResult decide(Object state, Map<String, Question> questions);
}
