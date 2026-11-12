package com.nacionservicios.emv.samples.airag.application.usecase;

import com.nacionservicios.emv.decision.model.Answer;
import com.nacionservicios.emv.decision.provider.DecisionRule;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Reglas deterministas del triage: son el proveedor por defecto y el fallback si un proveedor externo falla. */
@Configuration(proxyBeanMethods = false)
public class TicketRules {

    private static final List<String> BLOCKING = List.of("caido", "bloqueado", "no puedo");

    @Bean
    DecisionRule urgentRule() {
        return rule("urgent", text -> Optional.of(new Answer.Noul(isUrgent(text) ? 1.0 : 0.0)));
    }

    @Bean
    DecisionRule teamRule() {
        return rule("team", text -> {
            String team = containsAny(text, List.of("cobro", "pago", "tarjeta", "reembolso", "factura"))
                    ? "billing"
                    : containsAny(text, List.of("api", "webhook", "integra")) ? "integrations" : "support";
            return Optional.of(new Answer.Choice(team, 1.0, Map.of(team, 1.0)));
        });
    }

    @Bean
    DecisionRule severityRule() {
        return rule("severity", text -> {
            double score = containsAny(text, BLOCKING) ? 2.0 : containsAny(text, List.of("lento", "error")) ? 1.0 : 0.0;
            return Optional.of(new Answer.Score(score, 1.0, Map.of()));
        });
    }

    private static boolean isUrgent(String text) {
        return containsAny(text, BLOCKING) || text.contains("urgente");
    }

    private static boolean containsAny(String text, List<String> words) {
        return words.stream().anyMatch(text::contains);
    }

    private static DecisionRule rule(String question, Function<String, Optional<Answer>> logic) {
        return new DecisionRule() {
            @Override
            public String question() {
                return question;
            }

            @Override
            public Optional<Answer> evaluate(Map<String, Object> state) {
                return logic.apply(String.valueOf(state.getOrDefault("text", "")).toLowerCase());
            }
        };
    }
}
