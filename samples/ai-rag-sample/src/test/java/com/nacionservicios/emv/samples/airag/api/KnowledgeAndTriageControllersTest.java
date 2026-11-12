package com.nacionservicios.emv.samples.airag.api;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nacionservicios.emv.samples.airag.api.rest.KnowledgeController;
import com.nacionservicios.emv.samples.airag.api.rest.TriageController;
import com.nacionservicios.emv.samples.airag.domain.model.IngestionSummary;
import com.nacionservicios.emv.samples.airag.domain.model.KnowledgeAnswer;
import com.nacionservicios.emv.samples.airag.domain.model.TicketTriage;
import com.nacionservicios.emv.samples.airag.domain.port.in.AskKnowledgeUseCase;
import com.nacionservicios.emv.samples.airag.domain.port.in.IngestKnowledgeUseCase;
import com.nacionservicios.emv.samples.airag.domain.port.in.TriageTicketUseCase;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest({KnowledgeController.class, TriageController.class})
class KnowledgeAndTriageControllersTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AskKnowledgeUseCase ask;

    @MockitoBean
    private IngestKnowledgeUseCase ingest;

    @MockitoBean
    private TriageTicketUseCase triage;

    @Test
    void ask_whenQuestion_thenReturnsAnswerAndSources() throws Exception {
        when(ask.ask("hola?")).thenReturn(new KnowledgeAnswer("respuesta", List.of("a.md"), true));

        mockMvc.perform(post("/api/v1/knowledge/ask")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"hola?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.text").value("respuesta"))
                .andExpect(jsonPath("$.sources[0]").value("a.md"));
    }

    @Test
    void ask_whenBlankQuestion_thenBadRequest() throws Exception {
        mockMvc.perform(post("/api/v1/knowledge/ask")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\" \"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void ingest_whenCalled_thenReturnsSummary() throws Exception {
        when(ingest.ingestAll()).thenReturn(new IngestionSummary(2, 1, 9));

        mockMvc.perform(post("/api/v1/knowledge/ingest"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.documentsIngested").value(2))
                .andExpect(jsonPath("$.documentsSkipped").value(1));
    }

    @Test
    void triage_whenMessage_thenReturnsSuggestion() throws Exception {
        when(triage.triage("se cayo el cobro")).thenReturn(new TicketTriage("billing", true, 2.0, true, "rules"));

        mockMvc.perform(post("/api/v1/triage")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"se cayo el cobro\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.team").value("billing"))
                .andExpect(jsonPath("$.urgent").value(true));
    }
}
