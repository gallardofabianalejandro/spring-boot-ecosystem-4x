package ${package}.api;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ${package}.api.rest.MeController;
import ${package}.api.rest.OidcConfigController;
#if( $includeSample == "true" )
import ${package}.api.rest.SampleItemController;
import ${package}.domain.model.SampleItem;
import ${package}.domain.port.in.CreateSampleItemUseCase;
import ${package}.domain.port.in.DeleteSampleItemUseCase;
import ${package}.domain.port.in.ListSampleItemsUseCase;
import ${package}.domain.port.in.UpdateSampleItemUseCase;
import ${package}.domain.port.in.GetSampleItemUseCase;
#end
import ${package}.infrastructure.config.OidcSecurityConfig;
import com.nacionservicios.emv.oidc.autoconfigure.OidcAutoConfiguration;
import java.time.Instant;
#if( $includeSample == "true" )
import java.math.BigDecimal;
#end
import java.util.List;
#if( $includeSample == "true" )
import java.util.UUID;
#end
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Cadena OIDC real (resource server + conversor de roles) con el proveedor simulado: no hace falta Keycloak. */
#if( $includeSample == "true" )
@WebMvcTest(controllers = {MeController.class, OidcConfigController.class, SampleItemController.class}, properties = {
#else
@WebMvcTest(controllers = {MeController.class, OidcConfigController.class}, properties = {
#end
    "app.infra.security.mode=oidc",
    "app.oidc.issuer-uri=http://keycloak.test/realms/ecosystem",
    "app.oidc.client-id=ecosystem-spa"
})
@Import(OidcSecurityConfig.class)
@ImportAutoConfiguration(OidcAutoConfiguration.class)
class OidcApiTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private JwtDecoder decoder;
#if( $includeSample == "true" )

    @MockitoBean
    private CreateSampleItemUseCase createSampleItem;

    @MockitoBean
    private GetSampleItemUseCase getSampleItem;

    @MockitoBean
    private ListSampleItemsUseCase listSampleItems;

    @MockitoBean
    private UpdateSampleItemUseCase updateSampleItem;

    @MockitoBean
    private DeleteSampleItemUseCase deleteSampleItem;

    private static final UUID SAMPLE_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
#end

    private static Jwt token(String username, List<String> roles) {
        return Jwt.withTokenValue("good").header("alg", "RS256").issuer("http://keycloak.test/realms/ecosystem")
                .subject("sub-1").issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(300))
                .claim("preferred_username", username).claim("realm_access", Map.of("roles", roles)).build();
    }

    @BeforeEach
    void stubDecoder() {
        when(decoder.decode("good")).thenReturn(token("ana", List.of("USER", "ADMIN")));
        when(decoder.decode("bad")).thenThrow(new BadJwtException("firma invalida"));
    }

    @Test
    void config_whenNoToken_thenPublicAndExposesAuthorityAndClientId() throws Exception {
        mockMvc.perform(get("/api/auth/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authority").value("http://keycloak.test/realms/ecosystem"))
                .andExpect(jsonPath("$.clientId").value("ecosystem-spa"));
    }

    @Test
    void me_whenNoToken_thenUnauthorized() throws Exception {
        mockMvc.perform(get("/api/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void me_whenValidToken_thenReturnsUsernameAndRolesFromKeycloakClaims() throws Exception {
        mockMvc.perform(get("/api/me").header("Authorization", "Bearer good"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("ana"))
                .andExpect(jsonPath("$.roles[0]").value("ADMIN"))
                .andExpect(jsonPath("$.roles[1]").value("USER"));
    }

    @Test
    void me_whenInvalidToken_thenUnauthorized() throws Exception {
        mockMvc.perform(get("/api/me").header("Authorization", "Bearer bad")).andExpect(status().isUnauthorized());
    }

    @Test
    void me_whenNotBearerScheme_thenUnauthorized() throws Exception {
        mockMvc.perform(get("/api/me").header("Authorization", "Basic good")).andExpect(status().isUnauthorized());
    }
#if( $includeSample == "true" )

    @Test
    void sampleItems_whenNoToken_thenUnauthorized() throws Exception {
        mockMvc.perform(get("/api/v1/sample-items/" + SAMPLE_ID)).andExpect(status().isUnauthorized());
    }

    @Test
    void sampleItems_whenValidToken_thenOk() throws Exception {
        when(getSampleItem.getById(SAMPLE_ID)).thenReturn(new SampleItem(SAMPLE_ID, "ejemplo", null, 1, BigDecimal.TEN));

        mockMvc.perform(get("/api/v1/sample-items/" + SAMPLE_ID).header("Authorization", "Bearer good"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("ejemplo"));
    }
#end
}
