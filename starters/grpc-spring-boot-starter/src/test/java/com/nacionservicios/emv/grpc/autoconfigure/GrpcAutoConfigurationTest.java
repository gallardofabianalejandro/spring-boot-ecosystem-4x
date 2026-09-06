package com.nacionservicios.emv.grpc.autoconfigure;

import com.nacionservicios.emv.grpc.interceptor.MdcPropagatingServerInterceptor;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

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
    void whenUserInterceptorPresent_thenBacksOff() {
        contextRunner
                .withUserConfiguration(CustomInterceptorConfig.class)
                .run(context -> {
                    MdcPropagatingServerInterceptor bean = context.getBean(MdcPropagatingServerInterceptor.class);
                    assertThat(bean).isInstanceOf(CustomInterceptorConfig.MarkerInterceptor.class);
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
        MdcPropagatingServerInterceptor mdcPropagatingServerInterceptor(GrpcPlatformProperties properties) {
            return new MarkerInterceptor();
        }

        static class MarkerInterceptor extends MdcPropagatingServerInterceptor {
        }
    }
}
