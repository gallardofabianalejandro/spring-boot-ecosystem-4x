package com.nacionservicios.emv.graphql.autoconfigure;

import com.nacionservicios.emv.graphql.error.DomainExceptionResolver;
import com.nacionservicios.emv.graphql.web.CorrelationIdWebInterceptor;
import graphql.analysis.MaxQueryComplexityInstrumentation;
import graphql.analysis.MaxQueryDepthInstrumentation;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.graphql.execution.DataFetcherExceptionResolver;
import org.springframework.graphql.server.WebGraphQlInterceptor;

/**
 * Errores de dominio, limites de consulta y correlation-id para GraphQL. Inerte sin Spring for
 * GraphQL en el classpath; se apaga con {@code app.infra.graphql.enabled=false}.
 */
@AutoConfiguration(afterName = "org.springframework.boot.graphql.autoconfigure.GraphQlAutoConfiguration")
@EnableConfigurationProperties(GraphQlPlatformProperties.class)
@ConditionalOnClass(DataFetcherExceptionResolver.class)
@ConditionalOnProperty(prefix = "app.infra.graphql", name = "enabled", matchIfMissing = true)
public class GraphQlPlatformAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(DomainExceptionResolver.class)
    public DomainExceptionResolver domainExceptionResolver() {
        return new DomainExceptionResolver();
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(MaxQueryDepthInstrumentation.class)
    static class QueryLimitsConfiguration {

        @Bean
        @ConditionalOnMissingBean(MaxQueryDepthInstrumentation.class)
        MaxQueryDepthInstrumentation maxQueryDepthInstrumentation(GraphQlPlatformProperties properties) {
            return new MaxQueryDepthInstrumentation(properties.maxDepth());
        }

        @Bean
        @ConditionalOnMissingBean(MaxQueryComplexityInstrumentation.class)
        MaxQueryComplexityInstrumentation maxQueryComplexityInstrumentation(GraphQlPlatformProperties properties) {
            return new MaxQueryComplexityInstrumentation(properties.maxComplexity());
        }
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(WebGraphQlInterceptor.class)
    static class WebConfiguration {

        @Bean
        @ConditionalOnMissingBean(CorrelationIdWebInterceptor.class)
        CorrelationIdWebInterceptor correlationIdWebInterceptor() {
            return new CorrelationIdWebInterceptor();
        }
    }
}
