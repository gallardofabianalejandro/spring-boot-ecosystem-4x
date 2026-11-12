package com.nacionservicios.emv.oidc.converter;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

class ClaimRolesConverterTest {

    private static Jwt jwt(Map<String, Object> claims) {
        var builder = Jwt.withTokenValue("token").header("alg", "RS256").issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60)).subject("sub-1");
        claims.forEach(builder::claim);
        return builder.build();
    }

    private static List<String> names(ClaimRolesConverter converter, Jwt jwt) {
        return converter.convert(jwt).stream().map(Object::toString).sorted().toList();
    }

    @Test
    void convert_whenRealmAccessRoles_thenPrefixedAuthorities() {
        var converter = new ClaimRolesConverter(List.of("realm_access.roles"), "ROLE_");

        var result = names(converter, jwt(Map.of("realm_access", Map.of("roles", List.of("USER", "ADMIN")))));

        assertThat(result).containsExactly("ROLE_ADMIN", "ROLE_USER");
    }

    @Test
    void convert_whenSeveralPaths_thenMergesWithoutDuplicates() {
        var converter = new ClaimRolesConverter(List.of("realm_access.roles", "resource_access.app.roles"), "ROLE_");
        var claims = Map.<String, Object>of(
                "realm_access", Map.of("roles", List.of("USER")),
                "resource_access", Map.of("app", Map.of("roles", List.of("USER", "AUDITOR"))));

        assertThat(names(converter, jwt(claims))).containsExactly("ROLE_AUDITOR", "ROLE_USER");
    }

    @Test
    void convert_whenClaimMissing_thenEmpty() {
        var converter = new ClaimRolesConverter(List.of("realm_access.roles"), "ROLE_");

        assertThat(converter.convert(jwt(Map.of()))).isEmpty();
    }

    @Test
    void convert_whenIntermediateNodeIsNotAnObject_thenEmpty() {
        var converter = new ClaimRolesConverter(List.of("realm_access.roles"), "ROLE_");

        assertThat(converter.convert(jwt(Map.of("realm_access", "not-an-object")))).isEmpty();
    }

    @Test
    void convert_whenRolesIsNotAList_thenEmpty() {
        var converter = new ClaimRolesConverter(List.of("realm_access.roles"), "ROLE_");

        assertThat(converter.convert(jwt(Map.of("realm_access", Map.of("roles", "ADMIN"))))).isEmpty();
    }

    @Test
    void convert_whenBlankOrNonStringRoles_thenIgnored() {
        var converter = new ClaimRolesConverter(List.of("realm_access.roles"), "ROLE_");
        var roles = new java.util.ArrayList<Object>(java.util.Arrays.asList("USER", " ", null, 42));

        assertThat(names(converter, jwt(Map.of("realm_access", Map.of("roles", roles))))).containsExactly("ROLE_USER");
    }

    @Test
    void convert_whenCustomPrefix_thenItIsApplied() {
        var converter = new ClaimRolesConverter(List.of("groups"), "GRP_");

        assertThat(names(converter, jwt(Map.of("groups", List.of("ops"))))).containsExactly("GRP_ops");
    }
}
