package com.nacionservicios.emv.decision.model;

import java.util.Map;

/** Respuesta tipada. La confianza NO es una probabilidad calibrada (ADR-005): la aplicacion decide que umbral exigir. */
public sealed interface Answer permits Answer.Noul, Answer.Choice, Answer.Score, Answer.Undecided {

    /** Probabilidad (0..1) de "si". */
    record Noul(double probability) implements Answer {}

    record Choice(String choice, double confidence, Map<String, Double> probabilities) implements Answer {}

    /** Puntaje base 0 ponderado; puede caer entre niveles. */
    record Score(double score, double confidence, Map<String, Double> probabilities) implements Answer {}

    /** El proveedor no pudo o no debio decidir: sin regla, respuesta no interpretable o confianza insuficiente. */
    record Undecided(String reason) implements Answer {}

    static String typeOf(Answer answer) {
        return switch (answer) {
            case Noul n -> "noul";
            case Choice c -> "choice";
            case Score s -> "score";
            case Undecided u -> "undecided";
        };
    }
}
