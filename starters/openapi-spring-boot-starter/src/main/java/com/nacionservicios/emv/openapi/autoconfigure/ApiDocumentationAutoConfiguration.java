package com.nacionservicios.emv.openapi.autoconfigure;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Paths;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import io.swagger.v3.oas.models.tags.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springdoc.core.configuration.SpringDocConfiguration;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;

import java.util.List;

/**
 * Port de {@code ApiDocumentationAutoConfiguration} 3.x. Fix real respecto
 * del original: {@code servers}, {@code tags} y {@code security} ahora se
 * aplican al bean {@link OpenAPI} -- antes se declaraban en
 * {@link ApiDocProperties} pero el codigo nunca los leia.
 *
 * <p>El listener de {@code EnvironmentChangeEvent} vive aparte en
 * {@link OpenApiRefreshAutoConfiguration}, registrada por separado en
 * {@code AutoConfiguration.imports} -- mismo motivo que
 * {@code MdcWebAutoConfiguration} en el core: si esta clase tuviera el
 * listener con el tipo de spring-cloud-context en su firma, cargarla
 * explotaria con {@code NoClassDefFoundError} para un consumidor sin
 * spring-cloud, aunque el resto del starter le sirva igual.
 */
@AutoConfiguration(after = SpringDocConfiguration.class)
@ConditionalOnClass(org.springdoc.core.service.OpenAPIService.class)
@ConditionalOnProperty(prefix = "app.infra.openapi", name = "enabled", matchIfMissing = true)
@EnableConfigurationProperties(ApiDocProperties.class)
public class ApiDocumentationAutoConfiguration {

    private static final Logger log = LoggerFactory.getLogger(ApiDocumentationAutoConfiguration.class);

    private final ApiDocProperties properties;
    private final Environment env;

    public ApiDocumentationAutoConfiguration(ApiDocProperties properties, Environment env) {
        this.properties = properties;
        this.env = env;
        log.debug("ApiDocumentationAutoConfiguration inicializada: title='{}'", properties.title());
    }

    @Bean
    @ConditionalOnMissingBean(OpenAPI.class)
    public OpenAPI openApi() {
        String title = resolveWithFallback("app.infra.openapi.title", properties.title(), "API Documentation");
        String description = resolveWithFallback("app.infra.openapi.description", properties.description(), "API Description");
        String version = resolveWithFallback("app.infra.openapi.version", properties.version(), "1.0.0");

        OpenAPI openApi = new OpenAPI().info(new Info().title(title).description(description).version(version));
        openApi.setComponents(new Components());
        openApi.setPaths(new Paths());

        if (properties.contact() != null) {
            openApi.getInfo().setContact(new Contact()
                    .name(properties.contact().name())
                    .email(properties.contact().email())
                    .url(properties.contact().url()));
        }

        if (properties.servers() != null) {
            openApi.setServers(properties.servers().stream()
                    .map(s -> new Server().url(s.url()).description(s.description()))
                    .toList());
        }

        if (properties.tags() != null) {
            openApi.setTags(properties.tags().stream()
                    .map(t -> new Tag().name(t.name()).description(t.description()))
                    .toList());
        }

        applySecurity(openApi);

        return openApi;
    }

    private void applySecurity(OpenAPI openApi) {
        ApiDocProperties.Security security = properties.security();
        if (security == null || !security.enabled()) {
            return;
        }
        ApiDocProperties.ApiKey apiKey = security.apiKey();
        String headerName = apiKey != null ? apiKey.headerName() : "X-API-Key";
        String schemeName = "apiKeyAuth";

        openApi.getComponents().addSecuritySchemes(schemeName, new SecurityScheme()
                .type(SecurityScheme.Type.APIKEY)
                .in(SecurityScheme.In.HEADER)
                .name(headerName));
        openApi.addSecurityItem(new SecurityRequirement().addList(schemeName));
    }

    /**
     * Si el binding trajo el default (Config Server todavia no inyecto nada),
     * intenta el {@link Environment} directo como fallback -- patron validado
     * del 3.x, documentado en su CHANGELOG (ver 1.0.1-1.0.7).
     */
    private String resolveWithFallback(String key, String boundValue, String defaultValue) {
        if (defaultValue.equals(boundValue)) {
            String fromEnv = env.getProperty(key);
            if (fromEnv != null) {
                return fromEnv;
            }
        }
        return boundValue;
    }
}
