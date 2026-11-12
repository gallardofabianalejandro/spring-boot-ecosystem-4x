package com.nacionservicios.emv.decision.model;

import java.util.List;
import java.util.Map;

/** Pregunta cerrada sobre un estado: nunca pide texto libre. */
public sealed interface Question permits Question.Noul, Question.Choice, Question.Score {

    String instructions();

    /** Juicio si/no: responde la probabilidad de "si". */
    record Noul(String instructions) implements Question {}

    /** Elegir una opcion; {@code options} mapea etiqueta a descripcion. */
    record Choice(String instructions, Map<String, String> options) implements Question {
        public Choice {
            if (options == null || options.isEmpty()) {
                throw new IllegalArgumentException("Choice requiere al menos una opcion");
            }
            options = Map.copyOf(options);
        }
    }

    /** Puntuar contra niveles ordenados (base 0). */
    record Score(String instructions, List<String> levels) implements Question {
        public Score {
            if (levels == null || levels.size() < 2) {
                throw new IllegalArgumentException("Score requiere al menos dos niveles");
            }
            levels = List.copyOf(levels);
        }
    }
}
