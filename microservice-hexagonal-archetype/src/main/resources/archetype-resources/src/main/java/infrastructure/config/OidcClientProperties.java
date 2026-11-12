package ${package}.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * {@code issuerUri}: URL del proveedor OIDC (en local, el Keycloak de docker-local). Es la unica fuente: la usa el
 * servidor para validar tokens y el front, que la lee de GET /api/auth/config.
 * {@code clientId}: cliente publico (PKCE) con el que se loguea la pantalla.
 */
@ConfigurationProperties(prefix = "app.oidc")
public record OidcClientProperties(String issuerUri, @DefaultValue("ecosystem-spa") String clientId) {
}
