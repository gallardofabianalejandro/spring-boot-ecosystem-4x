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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** Modo B de web-ui contra Postgres real: registro, login por formulario, sesion y Basic de /api/** con los mismos usuarios. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
@ActiveProfiles("test")
class WebUsersFlowIntegrationTest {

    private final MockMvc mockMvc;
    private final JdbcTemplate jdbc;

    @Autowired
    WebUsersFlowIntegrationTest(MockMvc mockMvc, JdbcTemplate jdbc) {
        this.mockMvc = mockMvc;
        this.jdbc = jdbc;
    }

    private void register(String username, String password) throws Exception {
        mockMvc.perform(post("/register").with(csrf()).param("username", username).param("password", password))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?registered"));
    }

    @Test
    void register_whenValid_thenStoresBcryptHashNotThePassword() throws Exception {
        register("web-ana", "clave-segura-1");

        String hash = jdbc.queryForObject("SELECT password_hash FROM app_user WHERE username = 'web-ana'", String.class);
        assertThat(hash).startsWith("$2").doesNotContain("clave-segura-1");
    }

    @Test
    void register_whenUsernameTaken_thenShowsFormAgainWithError() throws Exception {
        register("web-dup", "clave-segura-1");

        mockMvc.perform(post("/register").with(csrf()).param("username", "web-dup").param("password", "clave-segura-1"))
                .andExpect(status().isOk());
    }

    @Test
    void login_whenCredentialsValid_thenRedirectsToDashboardAndSessionWorks() throws Exception {
        register("web-login", "clave-segura-1");

        var session = mockMvc.perform(formLogin("/login").user("web-login").password("clave-segura-1"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard"))
                .andReturn()
                .getRequest()
                .getSession();

        mockMvc.perform(get("/dashboard").session((org.springframework.mock.web.MockHttpSession) session))
                .andExpect(status().isOk());
    }

    @Test
    void login_whenPasswordWrong_thenRedirectsToLoginWithError() throws Exception {
        register("web-bad", "clave-segura-1");

        mockMvc.perform(formLogin("/login").user("web-bad").password("incorrecta"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?error"));
    }

    @Test
    void dashboard_whenAnonymous_thenRedirectsToLogin() throws Exception {
        mockMvc.perform(get("/dashboard").accept(MediaType.TEXT_HTML))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }
#if( $includeSample == "true" )

    @Test
    void api_whenNoCredentials_thenUnauthorized() throws Exception {
        mockMvc.perform(get("/api/v1/sample-items")).andExpect(status().isUnauthorized());
    }

    @Test
    void api_whenBasicWithRegisteredUser_thenOk() throws Exception {
        register("web-api", "clave-segura-1");

        mockMvc.perform(get("/api/v1/sample-items").with(httpBasic("web-api", "clave-segura-1")))
                .andExpect(status().isOk());
    }
#end
}
