package com.nacionservicios.emv.testing.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.SignedJWT;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class TestJwksTest {

    private static boolean verifies(TestJwks jwks, String token) throws Exception {
        var set = JWKSet.load(URI.create(jwks.uri()).toURL());
        var jwt = SignedJWT.parse(token);
        var key = (RSAKey) set.getKeyByKeyId(jwt.getHeader().getKeyID());
        return key != null && jwt.verify(new RSASSAVerifier(key));
    }

    @Test
    void token_whenIssuedByTheJwks_thenCarriesStandardClaimsAndVerifiesWithThePublishedKey() throws Exception {
        try (var jwks = TestJwks.start()) {
            var jwt = SignedJWT.parse(jwks.token("ana", List.of("USER")));

            assertThat(verifies(jwks, jwt.serialize())).isTrue();
            assertThat(jwt.getHeader().getType().getType()).isEqualTo("at+jwt");
            assertThat(jwt.getJWTClaimsSet().getIssuer()).isEqualTo("ecosystem");
            assertThat(jwt.getJWTClaimsSet().getAudience()).containsExactly("eshop-api");
            assertThat(jwt.getJWTClaimsSet().getStringListClaim("roles")).containsExactly("USER");
            assertThat(jwt.getJWTClaimsSet().getExpirationTime().toInstant()).isAfter(Instant.now());
        }
    }

    @Test
    void foreignToken_whenSignedWithAnotherKey_thenThePublishedKeysDoNotVerifyIt() throws Exception {
        try (var jwks = TestJwks.start()) {
            assertThat(verifies(jwks, TestJwks.foreignToken().build())).isFalse();
        }
    }

    @Test
    void token_whenCustomized_thenOverridesTypeIssuerAudienceAndExpiry() throws Exception {
        try (var jwks = TestJwks.start()) {
            var jwt = SignedJWT.parse(jwks.token().type("JWT").issuer("x").audience("y")
                    .expiresAt(Instant.now().minusSeconds(60)).build());

            assertThat(jwt.getHeader().getType().getType()).isEqualTo("JWT");
            assertThat(jwt.getJWTClaimsSet().getIssuer()).isEqualTo("x");
            assertThat(jwt.getJWTClaimsSet().getAudience()).containsExactly("y");
            assertThat(jwt.getJWTClaimsSet().getExpirationTime().toInstant()).isBefore(Instant.now());
        }
    }
}
