package com.nacionservicios.emv.oidc.converter;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

class OidcJwtAuthenticationConverterTest {

    private final OidcJwtAuthenticationConverter converter = new OidcJwtAuthenticationConverter(
            new ClaimRolesConverter(List.of("realm_access.roles"), "ROLE_"), "preferred_username");

    private static Jwt.Builder jwt() {
        return Jwt.withTokenValue("token").header("alg", "RS256").issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60)).subject("sub-123");
    }

    @Test
    void convert_whenPreferredUsernamePresent_thenItIsThePrincipalName() {
        var auth = converter.convert(jwt().claim("preferred_username", "ana").build());

        assertThat(auth.getName()).isEqualTo("ana");
    }

    @Test
    void convert_whenNoPreferredUsername_thenFallsBackToSubject() {
        var auth = converter.convert(jwt().build());

        assertThat(auth.getName()).isEqualTo("sub-123");
    }

    @Test
    void convert_whenRolesInToken_thenBecomeAuthorities() {
        var auth = converter.convert(jwt().claim("preferred_username", "ana")
                .claim("realm_access", Map.of("roles", List.of("USER", "ADMIN"))).build());

        assertThat(auth.getAuthorities()).extracting(Object::toString).containsExactlyInAnyOrder("ROLE_USER", "ROLE_ADMIN");
        assertThat(auth.isAuthenticated()).isTrue();
    }
}
