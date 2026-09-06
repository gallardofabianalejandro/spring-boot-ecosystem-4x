package com.nacionservicios.emv.httpclient.autoconfigure;

import com.nacionservicios.emv.httpclient.interceptor.CorrelationIdPropagatingInterceptor;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;

class HttpClientAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(HttpClientAutoConfiguration.class));

    @Test
    void whenRestClientInClasspath_thenRegistersInterceptor() {
        contextRunner.run(context ->
                assertThat(context).hasSingleBean(CorrelationIdPropagatingInterceptor.class));
    }

    @Test
    void whenDisabledByProperty_thenNoBean() {
        contextRunner
                .withPropertyValues("app.infra.httpclient.enabled=false")
                .run(context ->
                        assertThat(context).doesNotHaveBean(CorrelationIdPropagatingInterceptor.class));
    }

    @Test
    void whenUserInterceptorPresent_thenBacksOff() {
        contextRunner
                .withUserConfiguration(CustomInterceptorConfig.class)
                .run(context -> {
                    CorrelationIdPropagatingInterceptor bean = context.getBean(CorrelationIdPropagatingInterceptor.class);
                    assertThat(bean).isInstanceOf(CustomInterceptorConfig.MarkerInterceptor.class);
                });
    }

    @Test
    void whenEnabled_thenRestClientRegistered() {
        contextRunner.run(context ->
                assertThat(context).hasBean("httpClient"));
    }

    @Test
    void propertiesLoadedWithDefaults() {
        contextRunner.run(context -> {
            HttpClientPlatformProperties props = context.getBean(HttpClientPlatformProperties.class);
            assertThat(props.enabled()).isTrue();
        });
    }

    @Test
    void whenDisabledViaProperty_thenNoInterceptor() {
        contextRunner
                .withPropertyValues("app.infra.httpclient.enabled=false")
                .run(context ->
                        assertThat(context).doesNotHaveBean(CorrelationIdPropagatingInterceptor.class));
    }

    @Configuration
    static class CustomInterceptorConfig {

        @Bean
        CorrelationIdPropagatingInterceptor correlationIdPropagatingInterceptor() {
            return new MarkerInterceptor();
        }

        static class MarkerInterceptor extends CorrelationIdPropagatingInterceptor {
        }
    }
}
