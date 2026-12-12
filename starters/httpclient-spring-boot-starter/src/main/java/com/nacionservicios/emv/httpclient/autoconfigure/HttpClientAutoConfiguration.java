package com.nacionservicios.emv.httpclient.autoconfigure;

import com.nacionservicios.emv.httpclient.interceptor.AuthorizationRelayInterceptor;
import com.nacionservicios.emv.httpclient.interceptor.CorrelationIdPropagatingInterceptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.context.annotation.Bean;
import org.springframework.web.client.RestClient;

/**
 * Autoconfiguration del {@link RestClient} de la plataforma: timeouts por defecto, propagación de correlation-id y,
 * si se pide, reenvío del {@code Authorization} entrante.
 *
 * <p>El cliente se arma a partir del {@link RestClient.Builder} que ya define la aplicación (o Spring Boot), no de
 * uno estático: así conserva sus personalizaciones y la observabilidad de Boot, que es la que propaga el
 * {@code traceparent} en las llamadas salientes.
 *
 * <p>Inerte si {@code spring-web} no está en el classpath. Si la aplicación define su propio {@code RestClient}
 * llamado {@code httpClient}, este no se registra.
 */
@AutoConfiguration
@EnableConfigurationProperties(HttpClientPlatformProperties.class)
@ConditionalOnClass({RestClient.class, ClientHttpRequestFactoryBuilder.class})
@ConditionalOnProperty(prefix = "app.infra.httpclient", name = "enabled", matchIfMissing = true)
public class HttpClientAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public CorrelationIdPropagatingInterceptor correlationIdPropagatingInterceptor() {
        return new CorrelationIdPropagatingInterceptor();
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnClass(name = "jakarta.servlet.http.HttpServletRequest")
    @ConditionalOnProperty(prefix = "app.infra.httpclient", name = "relay-authorization", havingValue = "true")
    public AuthorizationRelayInterceptor authorizationRelayInterceptor() {
        return new AuthorizationRelayInterceptor();
    }

    @Bean
    @ConditionalOnMissingBean(name = "httpClient")
    public RestClient httpClient(
            HttpClientPlatformProperties properties,
            ObjectProvider<RestClient.Builder> builder,
            CorrelationIdPropagatingInterceptor correlationInterceptor,
            ObjectProvider<AuthorizationRelayInterceptor> relayInterceptor) {
        var settings = HttpClientSettings.defaults()
                .withConnectTimeout(properties.connectTimeout())
                .withReadTimeout(properties.readTimeout());
        var client = builder.getIfAvailable(RestClient::builder)
                .clone()
                .requestFactory(ClientHttpRequestFactoryBuilder.detect().build(settings))
                .requestInterceptor(correlationInterceptor);
        relayInterceptor.ifAvailable(client::requestInterceptor);
        return client.defaultHeader("User-Agent", "EMV-HTTP-Client/1.0").build();
    }
}
