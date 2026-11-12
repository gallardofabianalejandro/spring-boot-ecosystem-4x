package com.nacionservicios.emv.jwt.filter;

import com.nacionservicios.emv.jwt.autoconfigure.JwtProperties;
import com.nacionservicios.emv.jwt.token.JwtTokenService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Clock;
import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class JwtAuthFilterTest {

    private static final JwtProperties PROPS = new JwtProperties(true, "0123456789-0123456789-0123456789-ab",
            "ecosystem", Duration.ofMinutes(15), Duration.ofDays(7), List.of());

    private final JwtTokenService tokens = new JwtTokenService(PROPS, Clock.systemUTC());
    private final JwtAuthFilter filter = new JwtAuthFilter(tokens, List.of("/api/auth/login", "/actuator/**"));

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private MockHttpServletResponse run(MockHttpServletRequest request, MockFilterChain chain) throws Exception {
        var response = new MockHttpServletResponse();
        filter.doFilter(request, response, chain);
        return response;
    }

    private static MockHttpServletRequest get(String uri, String authorization) {
        var request = new MockHttpServletRequest("GET", uri);
        request.setRequestURI(uri);
        if (authorization != null) {
            request.addHeader("Authorization", authorization);
        }
        return request;
    }

    @Test
    void doFilter_whenValidAccessToken_thenContinuesWithAuthentication() throws Exception {
        var token = tokens.issueAccessToken("ana", List.of("ADMIN"));
        var chain = new MockFilterChain();

        var response = run(get("/api/items", "Bearer " + token), chain);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(chain.getRequest()).isNotNull();
        var auth = SecurityContextHolder.getContext().getAuthentication();
        assertThat(auth.getName()).isEqualTo("ana");
        assertThat(auth.getAuthorities()).extracting(Object::toString).containsExactly("ROLE_ADMIN");
    }

    @Test
    void doFilter_whenNoHeader_thenUnauthorizedAndChainNotCalled() throws Exception {
        var chain = new MockFilterChain();

        var response = run(get("/api/items", null), chain);

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(chain.getRequest()).isNull();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void doFilter_whenRefreshTokenUsedAsAccess_thenUnauthorized() throws Exception {
        var chain = new MockFilterChain();

        var response = run(get("/api/items", "Bearer " + tokens.issueRefreshToken("ana")), chain);

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(chain.getRequest()).isNull();
    }

    @Test
    void doFilter_whenGarbageToken_thenUnauthorized() throws Exception {
        var response = run(get("/api/items", "Bearer nope"), new MockFilterChain());

        assertThat(response.getStatus()).isEqualTo(401);
    }

    @Test
    void doFilter_whenNotBearerScheme_thenUnauthorized() throws Exception {
        var token = tokens.issueAccessToken("ana", List.of("USER"));

        var response = run(get("/api/items", "Basic " + token), new MockFilterChain());

        assertThat(response.getStatus()).isEqualTo(401);
    }

    @Test
    void doFilter_whenExcludedExactPath_thenPassesWithoutToken() throws Exception {
        var chain = new MockFilterChain();

        var response = run(get("/api/auth/login", null), chain);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(chain.getRequest()).isNotNull();
    }

    @Test
    void doFilter_whenExcludedPrefixPath_thenPassesWithoutToken() throws Exception {
        var chain = new MockFilterChain();

        run(get("/actuator/health", null), chain);

        assertThat(chain.getRequest()).isNotNull();
    }

    @Test
    void doFilter_whenLookalikePathOfExcluded_thenStillRequiresToken() throws Exception {
        var response = run(get("/api/auth/login-admin", null), new MockFilterChain());

        assertThat(response.getStatus()).isEqualTo(401);
    }
}
