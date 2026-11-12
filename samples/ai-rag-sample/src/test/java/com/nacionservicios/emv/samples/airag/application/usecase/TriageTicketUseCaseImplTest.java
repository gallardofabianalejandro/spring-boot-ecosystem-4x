package com.nacionservicios.emv.samples.airag.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import com.nacionservicios.emv.ai.redaction.RedactionService;
import com.nacionservicios.emv.decision.gateway.DefaultDecisionGateway;
import com.nacionservicios.emv.decision.provider.RulesDecisionProvider;
import com.nacionservicios.emv.samples.airag.domain.model.TicketTriage;
import java.util.List;
import org.junit.jupiter.api.Test;

class TriageTicketUseCaseImplTest {

    private TriageTicketUseCaseImpl useCase() {
        var rules = new TicketRules();
        var provider = new RulesDecisionProvider(List.of(rules.urgentRule(), rules.teamRule(), rules.severityRule()));
        return new TriageTicketUseCaseImpl(
                new DefaultDecisionGateway(provider, provider, List.of(), 0.0, new RedactionService(), null));
    }

    @Test
    void triage_whenPaymentsDown_thenBillingUrgentBlocking() {
        TicketTriage t = useCase().triage("El cobro con tarjeta esta caido y no puedo vender");

        assertThat(t.team()).isEqualTo("billing");
        assertThat(t.urgent()).isTrue();
        assertThat(t.severity()).isEqualTo(2.0);
        assertThat(t.fullyDecided()).isTrue();
        assertThat(t.provider()).isEqualTo("rules");
    }

    @Test
    void triage_whenWebhookQuestion_thenIntegrationsNotUrgent() {
        TicketTriage t = useCase().triage("Como configuro el webhook de la api?");

        assertThat(t.team()).isEqualTo("integrations");
        assertThat(t.urgent()).isFalse();
        assertThat(t.severity()).isZero();
    }

    @Test
    void triage_whenSlowError_thenMediumSeverity() {
        assertThat(useCase().triage("la pantalla esta lenta y da error").severity()).isEqualTo(1.0);
    }
}
