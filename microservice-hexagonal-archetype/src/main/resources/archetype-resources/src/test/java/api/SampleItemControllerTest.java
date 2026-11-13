#set( $caps = ",${capabilities}," )
#set( $caps = $caps.replace(",rabbitmq,", ",jms,") )
package ${package}.api;

import ${package}.api.rest.SampleItemController;
import ${package}.domain.model.SampleItem;
import ${package}.domain.port.in.CreateSampleItemUseCase;
import ${package}.domain.port.in.GetSampleItemUseCase;
#if( $caps.contains(",web-ui,") || $caps.contains(",jwt-auth,") || $caps.contains(",oidc-auth,") )
import org.springframework.security.test.context.support.WithMockUser;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
#end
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

#if( $caps.contains(",oidc-auth,") )
// Sin perfil de pruebas: el issuer-uri (obligatorio en produccion) se da aca para que el slice pueda armar el resource server.
@WebMvcTest(controllers = SampleItemController.class, properties = "app.oidc.issuer-uri=http://keycloak.test/realms/ecosystem")
#else
@WebMvcTest(SampleItemController.class)
#end
class SampleItemControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CreateSampleItemUseCase createUseCase;

    @MockitoBean
    private GetSampleItemUseCase getUseCase;

    @Test
#if( $caps.contains(",web-ui,") || $caps.contains(",jwt-auth,") || $caps.contains(",oidc-auth,") )
    @WithMockUser
#end
    void getById_whenExists_thenReturns200() throws Exception {
        when(getUseCase.getById("1")).thenReturn(new SampleItem("1", "ejemplo"));

        mockMvc.perform(get("/api/v1/sample-items/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("ejemplo"));
    }

    @Test
#if( $caps.contains(",web-ui,") || $caps.contains(",jwt-auth,") || $caps.contains(",oidc-auth,") )
    @WithMockUser
#end
    void create_whenValidBody_thenReturns201() throws Exception {
        when(createUseCase.create("nuevo")).thenReturn(new SampleItem("2", "nuevo"));

        mockMvc.perform(post("/api/v1/sample-items")
#if( $caps.contains(",web-ui,") || $caps.contains(",jwt-auth,") || $caps.contains(",oidc-auth,") )
                        .with(csrf())
#end
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"nuevo\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("2"));
    }
}
