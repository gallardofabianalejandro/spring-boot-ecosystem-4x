#set( $caps = ",${capabilities}," )
#set( $caps = $caps.replace(",rabbitmq,", ",jms,") )
#set( $oidc = $caps.contains(",oidc-auth,") )
package ${package}.api.graphql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

#if( $oidc )
import ${package}.infrastructure.config.OidcSecurityConfig;
#else
import ${package}.infrastructure.config.JwtSecurityConfig;
#end
import ${package}.domain.model.Paged;
import ${package}.domain.port.in.CreateSampleItemUseCase;
import ${package}.domain.port.in.GetSampleItemUseCase;
import ${package}.domain.port.in.ListSampleItemsUseCase;
import com.nacionservicios.emv.graphql.autoconfigure.GraphQlPlatformAutoConfiguration;
#if( $oidc )
import com.nacionservicios.emv.oidc.autoconfigure.OidcAutoConfiguration;
#else
import com.nacionservicios.emv.jwt.autoconfigure.JwtAutoConfiguration;
import com.nacionservicios.emv.jwt.token.JwtTokenService;
#end
#if( $oidc )
import java.time.Instant;
#end
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.graphql.autoconfigure.GraphQlAutoConfiguration;
import org.springframework.boot.graphql.autoconfigure.servlet.GraphQlWebMvcAutoConfiguration;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
#if( $oidc )
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
#end
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** El endpoint HTTP /graphql queda detras de la misma cadena de seguridad que REST: sin token, 401. */
#if( $oidc )
@WebMvcTest(controllers = SampleItemGraphQlController.class, properties = {
    "app.infra.security.mode=oidc",
    "app.oidc.issuer-uri=http://keycloak.test/realms/ecosystem",
    "app.oidc.client-id=ecosystem-spa"
})
@Import(OidcSecurityConfig.class)
@ImportAutoConfiguration({OidcAutoConfiguration.class, GraphQlAutoConfiguration.class, GraphQlWebMvcAutoConfiguration.class,
    GraphQlPlatformAutoConfiguration.class, ValidationAutoConfiguration.class})
#else
@WebMvcTest(controllers = SampleItemGraphQlController.class, properties = {
    "app.infra.security.mode=jwt",
    "app.infra.jwt.secret=test-only-secret-test-only-secret-0123456789",
    "app.auth.secure-cookie=true"
})
@Import(JwtSecurityConfig.class)
@ImportAutoConfiguration({JwtAutoConfiguration.class, GraphQlAutoConfiguration.class, GraphQlWebMvcAutoConfiguration.class,
    GraphQlPlatformAutoConfiguration.class, ValidationAutoConfiguration.class})
#end
class SampleItemGraphQlSecurityTest {

    private static final String QUERY = "{\"query\":\"{ sampleItems { totalElements } }\"}";

    @Autowired
    private MockMvc mockMvc;
#if( $oidc )

    @MockitoBean
    private JwtDecoder decoder;
#else

    @Autowired
    private JwtTokenService tokens;
#end

    @MockitoBean
    private CreateSampleItemUseCase createUseCase;

    @MockitoBean
    private GetSampleItemUseCase getUseCase;

    @MockitoBean
    private ListSampleItemsUseCase listUseCase;

    @Test
    void graphql_whenNoToken_thenUnauthorized() throws Exception {
        mockMvc.perform(post("/graphql").contentType(MediaType.APPLICATION_JSON).content(QUERY))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void graphql_whenValidToken_thenExecutesQuery() throws Exception {
        when(listUseCase.list(0, 20)).thenReturn(new Paged<>(List.of(), 0, 20, 0));
#if( $oidc )
        when(decoder.decode("good")).thenReturn(Jwt.withTokenValue("good").header("alg", "RS256")
                .subject("sub-1").issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(300)).build());
        var bearer = "Bearer good";
#else
        var bearer = "Bearer " + tokens.issueAccessToken("ana", List.of("USER"));
#end

        var started = mockMvc.perform(post("/graphql").header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(QUERY))
                .andReturn();
        // GraphQL sobre MVC responde async o directo segun el hilo que resuelva la consulta.
        var done = started.getRequest().isAsyncStarted() ? mockMvc.perform(asyncDispatch(started)).andReturn() : started;

        assertThat(done.getResponse().getStatus()).isEqualTo(200);
        assertThat(done.getResponse().getContentAsString()).contains("\"totalElements\":0");
    }
}
