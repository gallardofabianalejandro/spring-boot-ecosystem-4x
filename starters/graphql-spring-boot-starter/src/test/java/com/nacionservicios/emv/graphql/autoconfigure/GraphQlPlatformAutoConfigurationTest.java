package com.nacionservicios.emv.graphql.autoconfigure;

import com.nacionservicios.emv.graphql.error.DomainExceptionResolver;
import com.nacionservicios.emv.graphql.web.CorrelationIdWebInterceptor;
import graphql.analysis.MaxQueryComplexityInstrumentation;
import graphql.analysis.MaxQueryDepthInstrumentation;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

class GraphQlPlatformAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(GraphQlPlatformAutoConfiguration.class));

    @Test
    void context_whenDefault_thenAllBeansPresentWithDefaultLimits() {
        runner.run(ctx -> {
            assertThat(ctx).hasSingleBean(DomainExceptionResolver.class);
            assertThat(ctx).hasSingleBean(CorrelationIdWebInterceptor.class);
            assertThat(ctx).hasSingleBean(MaxQueryDepthInstrumentation.class);
            assertThat(ctx).hasSingleBean(MaxQueryComplexityInstrumentation.class);
            var props = ctx.getBean(GraphQlPlatformProperties.class);
            assertThat(props.maxDepth()).isEqualTo(10);
            assertThat(props.maxComplexity()).isEqualTo(200);
            assertThat(props.introspectionInProduction()).isFalse();
        });
    }

    @Test
    void context_whenDisabled_thenNoBeans() {
        runner.withPropertyValues("app.infra.graphql.enabled=false").run(ctx -> {
            assertThat(ctx).doesNotHaveBean(DomainExceptionResolver.class);
            assertThat(ctx).doesNotHaveBean(CorrelationIdWebInterceptor.class);
            assertThat(ctx).doesNotHaveBean(MaxQueryDepthInstrumentation.class);
        });
    }

    @Test
    void context_whenCustomLimits_thenBound() {
        runner.withPropertyValues("app.infra.graphql.max-depth=4", "app.infra.graphql.max-complexity=50").run(ctx -> {
            var props = ctx.getBean(GraphQlPlatformProperties.class);
            assertThat(props.maxDepth()).isEqualTo(4);
            assertThat(props.maxComplexity()).isEqualTo(50);
        });
    }

    @Test
    void context_whenCustomResolver_thenStarterBacksOff() {
        runner.withUserConfiguration(CustomResolverConfig.class).run(ctx -> {
            assertThat(ctx).hasSingleBean(DomainExceptionResolver.class);
            assertThat(ctx.getBean(DomainExceptionResolver.class)).isInstanceOf(CustomResolver.class);
        });
    }

    @Test
    void context_whenGraphQlAbsent_thenInert() {
        runner.withClassLoader(new FilteredClassLoader("org.springframework.graphql"))
                .run(ctx -> assertThat(ctx).doesNotHaveBean(DomainExceptionResolver.class));
    }

    static class CustomResolver extends DomainExceptionResolver {
    }

    @Configuration(proxyBeanMethods = false)
    static class CustomResolverConfig {
        @Bean
        DomainExceptionResolver custom() {
            return new CustomResolver();
        }
    }
}
