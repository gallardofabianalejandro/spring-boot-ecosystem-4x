package ${package}.api.rest;

import ${package}.api.response.OidcConfigResponse;
import ${package}.infrastructure.config.OidcClientProperties;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Datos publicos que la pantalla necesita para iniciar el login: asi la URL del proveedor se cambia sin recompilar el front. */
@RestController
public class OidcConfigController {

    private final OidcClientProperties properties;

    public OidcConfigController(OidcClientProperties properties) {
        this.properties = properties;
    }

    @GetMapping("/api/auth/config")
    public OidcConfigResponse config() {
        return new OidcConfigResponse(properties.issuerUri(), properties.clientId());
    }
}
