#set( $caps = ",${capabilities}," )
#set( $caps = $caps.replace(",rabbitmq,", ",jms,") )
package ${package}.api.spa;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

#if( $caps.contains(",oidc-auth,") )
import ${package}.api.rest.MeController;
import ${package}.infrastructure.config.OidcSecurityConfig;
import com.nacionservicios.emv.oidc.autoconfigure.OidcAutoConfiguration;
import org.springframework.security.oauth2.jwt.JwtDecoder;
#else
import ${package}.api.rest.AuthController;
import ${package}.domain.port.in.LoginUseCase;
import ${package}.domain.port.in.RefreshTokenUseCase;
import ${package}.infrastructure.config.JwtSecurityConfig;
import com.nacionservicios.emv.jwt.autoconfigure.JwtAutoConfiguration;
#end
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Con SPA: el shell y los assets son publicos, la API sigue exigiendo token. */
#if( $caps.contains(",oidc-auth,") )
@WebMvcTest(controllers = {AngularForwardController.class, MeController.class}, properties = {
    "app.infra.security.mode=oidc",
    "app.oidc.issuer-uri=http://keycloak.test/realms/ecosystem"
})
@Import(OidcSecurityConfig.class)
@ImportAutoConfiguration(OidcAutoConfiguration.class)
#else
@WebMvcTest(controllers = {AngularForwardController.class, AuthController.class}, properties = {
    "app.infra.security.mode=jwt",
    "app.infra.jwt.secret=test-only-secret-test-only-secret-0123456789"
})
@Import(JwtSecurityConfig.class)
@ImportAutoConfiguration(JwtAutoConfiguration.class)
#end
class SpaRoutingTest {

    @Autowired
    private MockMvc mockMvc;

#if( $caps.contains(",oidc-auth,") )
    @MockitoBean
    private JwtDecoder decoder;
#else
    @MockitoBean
    private LoginUseCase loginUseCase;

    @MockitoBean
    private RefreshTokenUseCase refreshUseCase;
#end

    @Test
    void spaRoutes_whenRequestedWithoutToken_thenForwardToIndex() throws Exception {
        for (String route : new String[] {"/login", "/register", "/dashboard", "/dashboard/profile", #if( $includeSample == "true" )"/items", #end"/forbidden", "/server-error"}) {
            mockMvc.perform(get(route)).andExpect(status().isOk()).andExpect(forwardedUrl("/index.html"));
        }
    }

    @Test
    void api_whenNoToken_thenStillUnauthorized() throws Exception {
#if( $caps.contains(",oidc-auth,") )
        mockMvc.perform(get("/api/me")).andExpect(status().isUnauthorized());
#else
        mockMvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
#end
        mockMvc.perform(get("/api/anything-else")).andExpect(status().isUnauthorized());
    }

    @Test
    void staticAssetOrUnknownPath_whenNoToken_thenNeverUnauthorized() throws Exception {
        mockMvc.perform(get("/main-ABC123.js")).andExpect(status().isNotFound());
        mockMvc.perform(get("/does-not-exist")).andExpect(status().isNotFound());
    }
}
