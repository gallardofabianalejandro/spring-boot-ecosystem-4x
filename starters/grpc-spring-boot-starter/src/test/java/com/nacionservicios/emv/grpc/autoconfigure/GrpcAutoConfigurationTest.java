package com.nacionservicios.emv.grpc.autoconfigure;

import com.nacionservicios.emv.grpc.interceptor.MdcPropagatingServerInterceptor;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.grpc.server.GlobalServerInterceptor;

import static org.assertj.core.api.Assertions.assertThat;

class GrpcAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(GrpcAutoConfiguration.class));

    @Test
    void whenGrpcInClasspath_thenRegistersInterceptor() {
        contextRunner.run(context ->
                assertThat(context).hasSingleBean(MdcPropagatingServerInterceptor.class));
    }

    @Test
    void whenDisabledByProperty_thenNoBean() {
        contextRunner
                .withPropertyValues("app.infra.grpc.enabled=false")
                .run(context ->
                        assertThat(context).doesNotHaveBean(MdcPropagatingServerInterceptor.class));
    }

    @Test
    void whenMdcPropagationDisabled_thenNoBean() {
        contextRunner
                .withPropertyValues("app.infra.grpc.mdc-propagation-enabled=false")
                .run(context ->
                        assertThat(context).doesNotHaveBean(MdcPropagatingServerInterceptor.class));
    }

    @Test
    void whenUserInterceptorPresent_thenBacksOff() {
        contextRunner
                .withUserConfiguration(CustomInterceptorConfig.class)
                .run(context -> {
                    MdcPropagatingServerInterceptor bean = context.getBean(MdcPropagatingServerInterceptor.class);
                    assertThat(bean).isInstanceOf(CustomInterceptorConfig.MarkerInterceptor.class);
                });
    }

    /**
     * La auto-configuración nativa de gRPC de Boot 4.1 descubre interceptores globales
     * buscando beans {@code ServerInterceptor} anotados con {@code @GlobalServerInterceptor}
     * ({@code DefaultGrpcServiceConfigurer#findGlobalInterceptors}). Si esta anotación
     * desaparece del bean, el interceptor deja de aplicarse solo.
     */
    @Test
    void interceptorBeanIsAnnotatedAsGlobalServerInterceptor() {
        contextRunner.run(context -> {
            String[] names = context.getBeanNamesForType(MdcPropagatingServerInterceptor.class);
            assertThat(names).hasSize(1);
            assertThat(context.getBeanFactory().findAnnotationOnBean(names[0], GlobalServerInterceptor.class))
                    .isNotNull();
        });
    }

    @Test
    void interceptorRunsBeforeBootObservationInterceptor() {
        assertThat(GrpcAutoConfiguration.MDC_INTERCEPTOR_ORDER).isNegative();
    }

    /**
     * Spring gRPC es optional: sin él en el classpath el bean se registra igual (para
     * cableado manual) y el contexto arranca — la anotación ausente se ignora.
     */
    @Test
    void whenSpringGrpcAbsent_thenContextStillStartsWithInterceptor() {
        contextRunner
                .withClassLoader(new FilteredClassLoader(GlobalServerInterceptor.class))
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(MdcPropagatingServerInterceptor.class);
                });
    }

    @Test
    void propertiesLoadedWithDefaults() {
        contextRunner.run(context -> {
            GrpcPlatformProperties props = context.getBean(GrpcPlatformProperties.class);
            assertThat(props.enabled()).isTrue();
            assertThat(props.mdcPropagationEnabled()).isTrue();
        });
    }

    @Test
    void propertiesCanBeOverridden() {
        contextRunner
                .withPropertyValues("app.infra.grpc.mdc-propagation-enabled=false")
                .run(context -> {
                    GrpcPlatformProperties props = context.getBean(GrpcPlatformProperties.class);
                    assertThat(props.mdcPropagationEnabled()).isFalse();
                });
    }

    @Configuration
    static class CustomInterceptorConfig {

        @Bean
        MdcPropagatingServerInterceptor mdcPropagatingServerInterceptor() {
            return new MarkerInterceptor();
        }

        static class MarkerInterceptor extends MdcPropagatingServerInterceptor {
        }
    }
}
