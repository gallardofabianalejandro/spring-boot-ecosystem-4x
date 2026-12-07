package ${package};

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** Modo C de web-ui contra Postgres real: /api/** solo con Bearer (sin sesion) y las pantallas con formulario y sesion. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
@ActiveProfiles("test")
class WebHybridFlowIntegrationTest {

    private final MockMvc mockMvc;

    @Autowired
    WebHybridFlowIntegrationTest(MockMvc mockMvc) {
        this.mockMvc = mockMvc;
    }

    private void registerOnWeb(String username, String password) throws Exception {
        mockMvc.perform(post("/register").with(csrf()).param("username", username).param("password", password))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?registered"));
    }

    private String bearerFor(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String body = result.getResponse().getContentAsString();
        return body.replaceAll(".*\"accessToken\":\"([^\"]+)\".*", "$1");
    }

#if( $includeSample == "true" )
#set( $apiPath = "/api/v1/sample-items" )
#else
#set( $apiPath = "/api/auth/me" )
#end
    @Test
    void api_whenNoToken_thenUnauthorizedAndNoSessionIsCreated() throws Exception {
        MvcResult result = mockMvc.perform(get("${apiPath}")).andExpect(status().isUnauthorized()).andReturn();

        assertThat(result.getRequest().getSession(false)).isNull();
    }

    @Test
    void api_whenBearerOfUserRegisteredOnWeb_thenOk() throws Exception {
        registerOnWeb("hyb-ana", "clave-segura-1");

        mockMvc.perform(get("${apiPath}")
                        .header("Authorization", "Bearer " + bearerFor("hyb-ana", "clave-segura-1")))
                .andExpect(status().isOk());
    }

    @Test
    void api_whenBasicInsteadOfBearer_thenUnauthorized() throws Exception {
        registerOnWeb("hyb-basic", "clave-segura-1");

        mockMvc.perform(get("${apiPath}").with(httpBasic("hyb-basic", "clave-segura-1")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void dashboard_whenAnonymous_thenRedirectsToLoginNotUnauthorized() throws Exception {
        mockMvc.perform(get("/dashboard").accept(MediaType.TEXT_HTML))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    void dashboard_whenFormLoginWithSameUser_thenOkWithSession() throws Exception {
        registerOnWeb("hyb-web", "clave-segura-1");

        MockHttpSession session = (MockHttpSession) mockMvc.perform(formLogin("/login").user("hyb-web").password("clave-segura-1"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard"))
                .andReturn()
                .getRequest()
                .getSession();

        mockMvc.perform(get("/dashboard").session(session)).andExpect(status().isOk());
    }

    @Test
    void login_whenPasswordWrong_thenWebRedirectsWithErrorAndApiGives401() throws Exception {
        registerOnWeb("hyb-bad", "clave-segura-1");

        mockMvc.perform(formLogin("/login").user("hyb-bad").password("incorrecta"))
                .andExpect(redirectedUrl("/login?error"));
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"hyb-bad\",\"password\":\"incorrecta\"}"))
                .andExpect(status().isUnauthorized());
    }
}
