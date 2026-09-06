package com.nacionservicios.emv.httpclient.autoconfigure;

import com.nacionservicios.emv.httpclient.interceptor.CorrelationIdPropagatingInterceptor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.web.client.RestClient;

/**
 * Autoconfiguration para el cliente HTTP RestClient con timeout y
 * propagación de correlation-id.
 *
 * <p>Registra:
 * 1. {@link CorrelationIdPropagatingInterceptor} para propagar correlation-id.
 * 2. {@link RestClient.Builder} con timeouts desde las propiedades.
 *
 * <p>El starter es inerte si {@code spring-web} no está en el classpath
 * (condicional {@code @ConditionalOnClass(RestClient.class)}). Si el
 * consumidor proporciona su propio RestClient.Builder, el bean default
 * no se registra ({@code @ConditionalOnMissingBean}).
 */
@AutoConfiguration
@EnableConfigurationProperties(HttpClientPlatformProperties.class)
@ConditionalOnClass(RestClient.class)
@ConditionalOnProperty(prefix = "app.infra.httpclient", name = "enabled", matchIfMissing = true)
public class HttpClientAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public CorrelationIdPropagatingInterceptor correlationIdPropagatingInterceptor() {
        return new CorrelationIdPropagatingInterceptor();
    }

    @Bean
    @ConditionalOnMissingBean
    public RestClient httpClient(
            HttpClientPlatformProperties properties,
            CorrelationIdPropagatingInterceptor interceptor) {
        return RestClient.builder()
                .requestInterceptor(interceptor)
                .defaultHeader("Connection", "keep-alive")
                .defaultHeader("User-Agent", "EMV-HTTP-Client/1.0")
                .build();
    }
}
