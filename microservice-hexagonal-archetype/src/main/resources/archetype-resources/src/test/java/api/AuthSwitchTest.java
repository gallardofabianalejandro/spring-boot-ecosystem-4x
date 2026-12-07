#set( $caps = ",${capabilities}," )
#set( $caps = $caps.replace(",rabbitmq,", ",jms,") )
package ${package}.api;

#if( $includeSample == "true" )
import ${package}.api.rest.SampleItemController;
import ${package}.domain.model.Paged;
import ${package}.domain.model.SampleItem;
import ${package}.domain.model.SampleItemData;
import ${package}.domain.port.in.CreateSampleItemUseCase;
import ${package}.domain.port.in.DeleteSampleItemUseCase;
import ${package}.domain.port.in.GetSampleItemUseCase;
import ${package}.domain.port.in.ListSampleItemsUseCase;
import ${package}.domain.port.in.UpdateSampleItemUseCase;
#end
import ${package}.infrastructure.config.OpenSecurityConfig;
#if( $includeSample == "true" )
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
#else
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
#end
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
#if( $includeSample == "true" )
import org.springframework.http.MediaType;
#end
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

#if( $includeSample == "true" )
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
#end
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Con app.auth.enabled=false la API responde sin credenciales ni CSRF. */
#if( $includeSample == "true" )
#set( $switchController = "SampleItemController" )
#else
#set( $switchController = "AuthSwitchTest.ProbeController" )
#end
#if( $caps.contains(",oidc-auth,") )
@WebMvcTest(controllers = ${switchController}.class, properties = {"app.auth.enabled=false", "app.oidc.issuer-uri=http://keycloak.test/realms/ecosystem"})
#else
@WebMvcTest(controllers = ${switchController}.class, properties = "app.auth.enabled=false")
#end
#if( $includeSample == "true" )
@Import(OpenSecurityConfig.class)
#else
@Import({OpenSecurityConfig.class, AuthSwitchTest.ProbeController.class})
#end
class AuthSwitchTest {

    @Autowired
    private MockMvc mockMvc;

#if( $includeSample == "true" )
    @MockitoBean
    private CreateSampleItemUseCase createUseCase;

    @MockitoBean
    private GetSampleItemUseCase getUseCase;

    @MockitoBean
    private ListSampleItemsUseCase listUseCase;

    @MockitoBean
    private UpdateSampleItemUseCase updateUseCase;

    @MockitoBean
    private DeleteSampleItemUseCase deleteUseCase;

    @Test
    void list_whenLoginIsOff_thenAnswersWithoutCredentials() throws Exception {
        when(listUseCase.list(0, 20)).thenReturn(new Paged<>(List.of(), 0, 20, 0));

        mockMvc.perform(get("/api/v1/sample-items")).andExpect(status().isOk());
    }

    @Test
    void create_whenLoginIsOff_thenNeedsNeitherTokenNorCsrf() throws Exception {
        var id = UUID.fromString("00000000-0000-0000-0000-000000000001");
        when(createUseCase.create(any(SampleItemData.class))).thenReturn(new SampleItem(id, "abierto", null, 1, BigDecimal.ONE));

        mockMvc.perform(post("/api/v1/sample-items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"abierto\",\"quantity\":1,\"price\":1}"))
                .andExpect(status().isCreated());
    }
#else
    @RestController
    static class ProbeController {

        @GetMapping("/api/probe")
        String read() {
            return "ok";
        }

        @PostMapping("/api/probe")
        String write() {
            return "ok";
        }
    }

    @Test
    void read_whenLoginIsOff_thenAnswersWithoutCredentials() throws Exception {
        mockMvc.perform(get("/api/probe")).andExpect(status().isOk());
    }

    @Test
    void write_whenLoginIsOff_thenNeedsNeitherTokenNorCsrf() throws Exception {
        mockMvc.perform(post("/api/probe")).andExpect(status().isOk());
    }
#end
}
