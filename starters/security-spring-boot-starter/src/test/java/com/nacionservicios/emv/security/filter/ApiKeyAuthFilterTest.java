package com.nacionservicios.emv.security.filter;

import com.nacionservicios.emv.security.autoconfigure.SecurityProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ApiKeyAuthFilterTest {

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static MockHttpServletRequest request(String uri, String apiKey) {
        var request = new MockHttpServletRequest("GET", uri);
        request.setRequestURI(uri);
        if (apiKey != null) {
            request.addHeader("X-API-Key", apiKey);
        }
        return request;
    }

    private static boolean passes(ApiKeyAuthFilter filter, String uri, String apiKey) throws Exception {
        var chain = new MockFilterChain();
        filter.doFilter(request(uri, apiKey), new MockHttpServletResponse(), chain);
        return chain.getRequest() != null;
    }

    private static List<String> defaultExcludedPaths() {
        var source = new org.springframework.boot.context.properties.source.MapConfigurationPropertySource(
                java.util.Map.of("app.infra.security.api-key.enabled", "false"));
        var props = new org.springframework.boot.context.properties.bind.Binder(source)
                .bindOrCreate("app.infra.security", SecurityProperties.class);
        return props.apiKey().excludedPaths();
    }

    @Test
    void doFilter_whenDefaultExcludedPaths_thenSwaggerAndActuatorPassWithoutKey() throws Exception {
        var filter = new ApiKeyAuthFilter("X-API-Key", "k", defaultExcludedPaths());

        assertThat(passes(filter, "/swagger-ui/index.html", null)).isTrue();
        assertThat(passes(filter, "/v3/api-docs/swagger-config", null)).isTrue();
        assertThat(passes(filter, "/actuator/health", null)).isTrue();
    }

    @Test
    void doFilter_whenPatternConfiguredWithoutLeadingSlash_thenStillExcludes() throws Exception {
        var filter = new ApiKeyAuthFilter("X-API-Key", "k", List.of("health", "internal/**"));

        assertThat(passes(filter, "/health", null)).isTrue();
        assertThat(passes(filter, "/internal/x/y", null)).isTrue();
    }

    @Test
    void doFilter_whenPathNotExcluded_thenRequiresKey() throws Exception {
        var filter = new ApiKeyAuthFilter("X-API-Key", "k", defaultExcludedPaths());

        assertThat(passes(filter, "/api/items", null)).isFalse();
        assertThat(passes(filter, "/api/items", "wrong")).isFalse();
        assertThat(passes(filter, "/api/items", "k")).isTrue();
    }

    @Test
    void doFilter_whenLookalikeOfExcludedPath_thenStillRequiresKey() throws Exception {
        var filter = new ApiKeyAuthFilter("X-API-Key", "k", List.of("/health"));

        assertThat(passes(filter, "/health-admin", null)).isFalse();
    }
}
