package com.nacionservicios.emv.samples.airag;

import static org.assertj.core.api.Assertions.assertThat;

import com.nacionservicios.emv.samples.airag.domain.port.in.AskKnowledgeUseCase;
import com.nacionservicios.emv.samples.airag.domain.port.in.IngestKnowledgeUseCase;
import com.nacionservicios.emv.samples.airag.domain.port.in.TriageTicketUseCase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/** Flujo completo sin credenciales: pgvector real, embeddings ONNX locales y modelo de chat offline. */
@SpringBootTest(properties = {"app.sample.docs-dir=src/test/resources/knowledge", "spring.ai.model.chat=none"})
@Import(TestcontainersConfig.class)
@ActiveProfiles({"test", "offline"})
class OfflineFlowTest {

    @Autowired
    private IngestKnowledgeUseCase ingest;

    @Autowired
    private AskKnowledgeUseCase ask;

    @Autowired
    private TriageTicketUseCase triage;

    @Test
    void flow_whenIngestTwiceThenAsk_thenIdempotentAndGrounded() {
        var first = ingest.ingestAll();
        var second = ingest.ingestAll();

        assertThat(first.documentsIngested()).isEqualTo(2);
        assertThat(second.documentsIngested()).isZero();
        assertThat(second.documentsSkipped()).isEqualTo(2);

        var grounded = ask.ask("A que hora corre el cierre de conciliacion?");
        assertThat(grounded.answered()).isTrue();
        assertThat(grounded.sources()).contains("conciliacion.md");
        assertThat(grounded.text()).contains("tres de la manana");

        var unrelated = ask.ask("Cual es la capital de Mongolia?");
        assertThat(unrelated.answered()).isFalse();
    }

    @Test
    void triage_whenDefaultRulesProvider_thenSuggestionWithoutExternalCalls() {
        var t = triage.triage("El webhook de la api esta caido");

        assertThat(t.provider()).isEqualTo("rules");
        assertThat(t.team()).isEqualTo("integrations");
        assertThat(t.urgent()).isTrue();
    }
}
