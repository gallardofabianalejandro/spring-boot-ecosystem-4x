package com.nacionservicios.emv.security.resource;

import com.nacionservicios.emv.security.autoconfigure.SecurityProperties;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.source.JWKSourceBuilder;
import com.nimbusds.jose.proc.DefaultJOSEObjectTypeVerifier;
import com.nimbusds.jose.proc.JWSVerificationKeySelector;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jose.util.DefaultResourceRetriever;
import com.nimbusds.jwt.proc.DefaultJWTProcessor;
import java.net.MalformedURLException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.JwtTypeValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/** Arma el {@link JwtDecoder} del modo resource: JWKS (RS256, at+jwt, audience) o secreto HS256 en local/test. */
public final class ResourceJwtDecoders {

    private static final int CONNECT_TIMEOUT_MS = 2000;
    private static final int READ_TIMEOUT_MS = 2000;
    private static final int JWKS_SIZE_LIMIT_BYTES = 50 * 1024;
    private static final int MIN_SECRET_BYTES = 32;

    private ResourceJwtDecoders() {
    }

    public static JwtDecoder create(SecurityProperties.Resource resource) {
        boolean jwks = notBlank(resource.jwksUri());
        if (!jwks && !hasSecret(resource.secret())) {
            throw new IllegalArgumentException(
                    "app.infra.security.resource.jwks-uri es obligatorio (o secret de 32+ bytes solo en local/test)");
        }
        var decoder = jwks ? jwksDecoder(resource.jwksUri()) : secretDecoder(resource.secret());
        var validators = new ArrayList<OAuth2TokenValidator<Jwt>>();
        validators.add(new JwtTimestampValidator());
        validators.add(new JwtIssuerValidator(resource.issuer()));
        if (jwks) {
            validators.add(new JwtTypeValidator("at+jwt"));
        }
        if (notBlank(resource.audience())) {
            validators.add(audience(resource.audience()));
        }
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(validators));
        return decoder;
    }

    private static NimbusJwtDecoder jwksDecoder(String jwksUri) {
        try {
            var retriever = new DefaultResourceRetriever(CONNECT_TIMEOUT_MS, READ_TIMEOUT_MS, JWKS_SIZE_LIMIT_BYTES);
            var source = JWKSourceBuilder.<SecurityContext>create(URI.create(jwksUri).toURL(), retriever).build();
            var processor = new DefaultJWTProcessor<SecurityContext>();
            processor.setJWSTypeVerifier(new DefaultJOSEObjectTypeVerifier<>(new JOSEObjectType("at+jwt")));
            processor.setJWSKeySelector(new JWSVerificationKeySelector<>(JWSAlgorithm.RS256, source));
            return new NimbusJwtDecoder(processor);
        } catch (MalformedURLException | IllegalArgumentException e) {
            throw new IllegalArgumentException("app.infra.security.resource.jwks-uri no es una URL valida", e);
        }
    }

    private static NimbusJwtDecoder secretDecoder(String secret) {
        var key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        return NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
    }

    private static OAuth2TokenValidator<Jwt> audience(String expected) {
        var error = new OAuth2Error("invalid_token", "audience invalida", null);
        return jwt -> jwt.getAudience() != null && jwt.getAudience().contains(expected)
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(error);
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }

    private static boolean hasSecret(String secret) {
        return notBlank(secret) && secret.getBytes(StandardCharsets.UTF_8).length >= MIN_SECRET_BYTES;
    }
}
