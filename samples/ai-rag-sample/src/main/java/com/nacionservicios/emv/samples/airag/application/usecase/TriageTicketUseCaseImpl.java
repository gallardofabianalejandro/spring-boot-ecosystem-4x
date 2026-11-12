package com.nacionservicios.emv.samples.airag.application.usecase;

import com.nacionservicios.emv.decision.gateway.DecisionGateway;
import com.nacionservicios.emv.decision.model.Answer;
import com.nacionservicios.emv.decision.model.Question;
import com.nacionservicios.emv.samples.airag.domain.model.TicketTriage;
import com.nacionservicios.emv.samples.airag.domain.port.in.TriageTicketUseCase;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/** Clasifica un ticket con preguntas cerradas. La salida es una sugerencia: no ejecuta ninguna accion. */
@Service
public class TriageTicketUseCaseImpl implements TriageTicketUseCase {

    static final Map<String, Question> QUESTIONS = Map.of(
            "urgent", new Question.Noul("El cliente necesita atencion urgente?"),
            "team", new Question.Choice("Que equipo debe atenderlo?", Map.of(
                    "billing", "Cobros, pagos y reembolsos",
                    "integrations", "APIs, webhooks e integraciones",
                    "support", "Otras consultas")),
            "severity", new Question.Score("Que severidad tiene?", List.of("Cosmetico", "Con workaround", "Bloqueante")));

    private final DecisionGateway gateway;

    public TriageTicketUseCaseImpl(DecisionGateway gateway) {
        this.gateway = gateway;
    }

    @Override
    public TicketTriage triage(String message) {
        var result = gateway.decide(Map.of("text", message), QUESTIONS);
        var answers = result.answers();
        boolean decided = answers.values().stream().noneMatch(a -> a instanceof Answer.Undecided);
        String team = answers.get("team") instanceof Answer.Choice c ? c.choice() : "sin-asignar";
        boolean urgent = answers.get("urgent") instanceof Answer.Noul n && n.probability() >= 0.5;
        double severity = answers.get("severity") instanceof Answer.Score s ? s.score() : 0.0;
        return new TicketTriage(team, urgent, severity, decided, result.provider());
    }
}
