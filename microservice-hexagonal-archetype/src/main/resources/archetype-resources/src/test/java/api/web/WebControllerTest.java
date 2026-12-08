#set( $caps = ",${capabilities}," )
#set( $webDb = $caps.contains(",web-ui-users,") || $caps.contains(",web-ui-hybrid,") )
package ${package}.api.web;

#if( $includeSample == "true" )
import static org.mockito.Mockito.when;
#end
#if( $includeSample == "true" )
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
#end
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
#if( $includeSample == "true" )
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
#end
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

#if( $includeSample == "true" )
import ${package}.domain.model.SampleItem;
import ${package}.domain.model.SampleItemData;
import java.math.BigDecimal;
import java.util.UUID;
import ${package}.domain.port.in.CreateSampleItemUseCase;
#end
import ${package}.infrastructure.config.WebSecurityConfig;
#if( $webDb )
import ${package}.domain.port.out.UserRepository;
#end
import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(WebController.class)
@Import(WebSecurityConfig.class)
@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)
@TestPropertySource(properties = {"app.web.username=test", "app.web.password=test"})
class WebControllerTest {

    private final MockMvc mockMvc;

#if( $includeSample == "true" )
    @MockitoBean
    private CreateSampleItemUseCase createUseCase;
#end
#if( $webDb )

    @MockitoBean
    private UserRepository users;
#end

    WebControllerTest(MockMvc mockMvc) {
        this.mockMvc = mockMvc;
    }

    @Test
    void index_whenAnonymous_thenReturns200() throws Exception {
        mockMvc.perform(get("/")).andExpect(status().isOk());
    }

    @Test
    void dashboard_whenAnonymous_thenRedirectsToLogin() throws Exception {
        mockMvc.perform(get("/dashboard").accept(MediaType.TEXT_HTML))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    @WithMockUser(username = "test")
    void dashboard_whenAuthenticated_thenShowsUsername() throws Exception {
        mockMvc.perform(get("/dashboard"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("test")));
    }
#if( $includeSample == "true" )

    @Test
    @WithMockUser
    void create_whenValidName_thenReturnsFragmentWithItem() throws Exception {
        when(createUseCase.create(org.mockito.ArgumentMatchers.any(SampleItemData.class)))
                .thenReturn(new SampleItem(UUID.randomUUID(), "nuevo", null, 0, BigDecimal.ZERO));

        var result = mockMvc.perform(post("/dashboard/items").param("name", "nuevo").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("nuevo")))
                .andReturn();

        ModelTypeAssertions.assertNoDomainTypes(result);
    }

    @Test
    @WithMockUser
    void create_whenBlankName_thenReturnsFragmentWithError() throws Exception {
        mockMvc.perform(post("/dashboard/items").param("name", " ").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("obligatorio")));
    }
#end
}
