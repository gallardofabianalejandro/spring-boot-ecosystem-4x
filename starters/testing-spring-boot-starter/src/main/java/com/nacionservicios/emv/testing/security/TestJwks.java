package com.nacionservicios.emv.testing.security;

import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

/**
 * Emisor de tokens de prueba: sirve un JWKS por HTTP local y firma access tokens RS256 (typ at+jwt). Permite
 * probar la ruta real de validacion (modo resource) sin secretos compartidos.
 */
public final class TestJwks implements AutoCloseable {

    private final RSAKey key;
    private final HttpServer server;

    private TestJwks(RSAKey key, HttpServer server) {
        this.key = key;
        this.server = server;
    }

    public static TestJwks start() {
        try {
            var key = new RSAKeyGenerator(2048).keyID(UUID.randomUUID().toString()).generate();
            var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            var body = new JWKSet(key.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
            server.createContext("/.well-known/jwks.json", exchange -> {
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                try (var out = exchange.getResponseBody()) {
                    out.write(body);
                }
            });
            server.start();
            return new TestJwks(key, server);
        } catch (Exception e) {
            throw new IllegalStateException("no se pudo iniciar el JWKS de prueba", e);
        }
    }

    public String uri() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/.well-known/jwks.json";
    }

    /** Token valido: emisor ecosystem, audiencia eshop-api, vence en 10 minutos. */
    public String token(String subject, List<String> roles) {
        return token().subject(subject).roles(roles).build();
    }

    public TokenBuilder token() {
        return new TokenBuilder(key);
    }

    /** Un token firmado con una clave que el JWKS no publica. */
    public static TokenBuilder foreignToken() {
        try {
            return new TokenBuilder(new RSAKeyGenerator(2048).keyID(UUID.randomUUID().toString()).generate());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public void close() {
        server.stop(0);
    }

    public static final class TokenBuilder {
        private final RSAKey signer;
        private String subject = "test-user";
        private List<String> roles = List.of();
        private String issuer = "ecosystem";
        private List<String> audience = List.of("eshop-api");
        private String type = "at+jwt";
        private Instant expiresAt = Instant.now().plus(Duration.ofMinutes(10));

        private TokenBuilder(RSAKey signer) {
            this.signer = signer;
        }

        public TokenBuilder subject(String value) {
            this.subject = value;
            return this;
        }

        public TokenBuilder roles(List<String> value) {
            this.roles = value;
            return this;
        }

        public TokenBuilder issuer(String value) {
            this.issuer = value;
            return this;
        }

        public TokenBuilder audience(String value) {
            this.audience = List.of(value);
            return this;
        }

        public TokenBuilder type(String value) {
            this.type = value;
            return this;
        }

        public TokenBuilder expiresAt(Instant value) {
            this.expiresAt = value;
            return this;
        }

        public String build() {
            try {
                var claims = new JWTClaimsSet.Builder()
                        .subject(subject)
                        .issuer(issuer)
                        .audience(audience)
                        .claim("roles", roles)
                        .jwtID(UUID.randomUUID().toString())
                        .issueTime(new Date())
                        .expirationTime(Date.from(expiresAt))
                        .build();
                var header = new JWSHeader.Builder(JWSAlgorithm.RS256)
                        .keyID(signer.getKeyID())
                        .type(new JOSEObjectType(type))
                        .build();
                var jwt = new SignedJWT(header, claims);
                jwt.sign(new RSASSASigner(signer));
                return jwt.serialize();
            } catch (Exception e) {
                throw new IllegalStateException("no se pudo firmar el token de prueba", e);
            }
        }
    }
}
