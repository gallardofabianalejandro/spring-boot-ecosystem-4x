package com.nacionservicios.emv.openapi.autoconfigure;

import io.swagger.v3.oas.models.OpenAPI;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

class ApiDocumentationAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ApiDocumentationAutoConfiguration.class));

    @Test
    void openApi_whenEnabled_thenRegistersDefaultBean() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(OpenAPI.class);
            assertThat(context.getBean(OpenAPI.class).getInfo().getTitle()).isEqualTo("API Documentation");
        });
    }

    @Test
    void openApi_whenDisabledByProperty_thenNoBean() {
        contextRunner
                .withPropertyValues("app.infra.openapi.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(OpenAPI.class));
    }

    @Test
    void openApi_whenUserBeanPresent_thenBacksOff() {
        contextRunner
                .withUserConfiguration(CustomOpenApiConfig.class)
                .run(context -> assertThat(context.getBean(OpenAPI.class).getInfo().getTitle())
                        .isEqualTo("Custom Title"));
    }

    @Test
    void openApi_withServersTagsAndSecurity_thenAppliesThemToBean() {
        contextRunner
                .withPropertyValues(
                        "app.infra.openapi.servers[0].url=https://api.example.com",
                        "app.infra.openapi.servers[0].description=Prod",
                        "app.infra.openapi.tags[0].name=payments",
                        "app.infra.openapi.tags[0].description=Payments API",
                        "app.infra.openapi.security.enabled=true",
                        "app.infra.openapi.security.api-key.header-name=X-Custom-Key")
                .run(context -> {
                    OpenAPI openApi = context.getBean(OpenAPI.class);
                    assertThat(openApi.getServers()).hasSize(1);
                    assertThat(openApi.getServers().get(0).getUrl()).isEqualTo("https://api.example.com");
                    assertThat(openApi.getTags()).hasSize(1);
                    assertThat(openApi.getTags().get(0).getName()).isEqualTo("payments");
                    assertThat(openApi.getComponents().getSecuritySchemes()).containsKey("apiKeyAuth");
                    assertThat(openApi.getComponents().getSecuritySchemes().get("apiKeyAuth").getName())
                            .isEqualTo("X-Custom-Key");
                    assertThat(openApi.getSecurity()).isNotEmpty();
                });
    }

    @Configuration
    static class CustomOpenApiConfig {
        @Bean
        OpenAPI openApi() {
            return new OpenAPI().info(new io.swagger.v3.oas.models.info.Info().title("Custom Title"));
        }
    }
}
