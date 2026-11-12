package com.nacionservicios.emv.samples.airag.api;

import com.nacionservicios.emv.samples.airag.api.rest.SampleItemController;
import com.nacionservicios.emv.samples.airag.domain.model.SampleItem;
import com.nacionservicios.emv.samples.airag.domain.port.in.CreateSampleItemUseCase;
import com.nacionservicios.emv.samples.airag.domain.port.in.GetSampleItemUseCase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(SampleItemController.class)
class SampleItemControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CreateSampleItemUseCase createUseCase;

    @MockitoBean
    private GetSampleItemUseCase getUseCase;

    @Test
    void getById_whenExists_thenReturns200() throws Exception {
        when(getUseCase.getById("1")).thenReturn(new SampleItem("1", "ejemplo"));

        mockMvc.perform(get("/api/v1/sample-items/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("ejemplo"));
    }

    @Test
    void create_whenValidBody_thenReturns201() throws Exception {
        when(createUseCase.create("nuevo")).thenReturn(new SampleItem("2", "nuevo"));

        mockMvc.perform(post("/api/v1/sample-items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"nuevo\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("2"));
    }
}
