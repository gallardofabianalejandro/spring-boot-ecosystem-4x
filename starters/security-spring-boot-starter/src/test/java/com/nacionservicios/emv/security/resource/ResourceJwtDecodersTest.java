package com.nacionservicios.emv.security.resource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nacionservicios.emv.security.autoconfigure.SecurityProperties;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.JwtException;

class ResourceJwtDecodersTest {

    private static final String SECRET = "test-only-secret-test-only-secret-0123456789";

    private static SecurityProperties.Resource resource(String jwksUri, String audience, String secret) {
        return new SecurityProperties.Resource(jwksUri, "ecosystem", audience, secret, "roles", "/api/**", List.of());
    }

    private static RSAKey newKey() throws Exception {
        return new RSAKeyGenerator(2048).keyID(UUID.randomUUID().toString()).generate();
    }

    private static String rsaToken(RSAKey key, String typ, String issuer, List<String> audience, Instant expires) throws Exception {
        var claims = new JWTClaimsSet.Builder().subject("ana").issuer(issuer).audience(audience)
                .expirationTime(Date.from(expires)).build();
        var header = new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID());
        if (typ != null) {
            header.type(new JOSEObjectType(typ));
        }
        var jwt = new SignedJWT(header.build(), claims);
        jwt.sign(new RSASSASigner(key));
        return jwt.serialize();
    }

    private static String hsToken(String secret) throws Exception {
        var claims = new JWTClaimsSet.Builder().subject("ana").issuer("ecosystem")
                .expirationTime(Date.from(Instant.now().plusSeconds(60))).build();
        var jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        jwt.sign(new MACSigner(secret.getBytes(StandardCharsets.UTF_8)));
        return jwt.serialize();
    }

    private static HttpServer jwksServer(RSAKey key) throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var json = new JWKSet(key.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
        server.createContext("/jwks", exchange -> {
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, json.length);
            try (var out = exchange.getResponseBody()) {
                out.write(json);
            }
        });
        server.start();
        return server;
    }

    private static String uri(HttpServer server) {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/jwks";
    }

    @Test
    void create_whenJwks_thenAcceptsValidAndRejectsForgedWrongTypeIssuerAudienceAndExpired() throws Exception {
        var trusted = newKey();
        var server = jwksServer(trusted);
        try {
            var decoder = ResourceJwtDecoders.create(resource(uri(server), "eshop-api", null));
            var soon = Instant.now().plusSeconds(60);

            assertThat(decoder.decode(rsaToken(trusted, "at+jwt", "ecosystem", List.of("eshop-api"), soon)).getSubject()).isEqualTo("ana");
            assertThatThrownBy(() -> decoder.decode(rsaToken(newKey(), "at+jwt", "ecosystem", List.of("eshop-api"), soon))).isInstanceOf(JwtException.class);
            assertThatThrownBy(() -> decoder.decode(rsaToken(trusted, "JWT", "ecosystem", List.of("eshop-api"), soon))).isInstanceOf(JwtException.class);
            assertThatThrownBy(() -> decoder.decode(rsaToken(trusted, "at+jwt", "otro", List.of("eshop-api"), soon))).isInstanceOf(JwtException.class);
            assertThatThrownBy(() -> decoder.decode(rsaToken(trusted, "at+jwt", "ecosystem", List.of("otro-sistema"), soon))).isInstanceOf(JwtException.class);
            assertThatThrownBy(() -> decoder.decode(rsaToken(trusted, "at+jwt", "ecosystem", List.of("eshop-api"), Instant.now().minusSeconds(3600)))).isInstanceOf(JwtException.class);
            assertThatThrownBy(() -> decoder.decode(hsToken(SECRET))).isInstanceOf(JwtException.class);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void create_whenJwksUnreachable_thenFailsClosed() throws Exception {
        var key = newKey();
        var server = jwksServer(key);
        var resource = resource(uri(server), null, null);
        server.stop(0);
        var decoder = ResourceJwtDecoders.create(resource);

        assertThatThrownBy(() -> decoder.decode(rsaToken(key, "at+jwt", "ecosystem", List.of("x"), Instant.now().plusSeconds(60))))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void create_whenOnlySecret_thenHs256ForLocalAndTest() throws Exception {
        var decoder = ResourceJwtDecoders.create(resource(null, null, SECRET));

        assertThat(decoder.decode(hsToken(SECRET)).getSubject()).isEqualTo("ana");
        assertThatThrownBy(() -> decoder.decode(hsToken("otro-secreto-otro-secreto-otro-secreto-12"))).isInstanceOf(JwtException.class);
    }

    @Test
    void create_whenNeitherJwksNorLongSecret_thenFailsAtStartup() {
        assertThatThrownBy(() -> ResourceJwtDecoders.create(resource(null, null, null))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ResourceJwtDecoders.create(resource(" ", null, "corto"))).isInstanceOf(IllegalArgumentException.class);
    }
}
