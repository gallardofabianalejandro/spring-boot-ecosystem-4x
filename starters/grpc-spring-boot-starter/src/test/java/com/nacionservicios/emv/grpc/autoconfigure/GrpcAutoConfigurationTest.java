package com.nacionservicios.emv.grpc.autoconfigure;

import com.nacionservicios.emv.grpc.client.GrpcChannelRegistry;
import com.nacionservicios.emv.grpc.client.GrpcClientInterceptor;
import com.nacionservicios.emv.grpc.error.ErrorMappingServerInterceptor;
import com.nacionservicios.emv.grpc.interceptor.IdempotencyKeyServerInterceptor;
import com.nacionservicios.emv.grpc.interceptor.MdcPropagatingServerInterceptor;
import com.nacionservicios.emv.grpc.security.JwtServerInterceptor;
import com.nacionservicios.emv.grpc.support.Jwts;
import org.springframework.grpc.client.GlobalClientInterceptor;
import java.time.Duration;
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

    @Test
    void whenNoJwtDecoder_thenNoJwtInterceptor() {
        contextRunner.run(context -> assertThat(context).doesNotHaveBean(JwtServerInterceptor.class));
    }

    @Test
    void whenJwtDecoderPresent_thenJwtInterceptorRegisteredAndGlobal() {
        contextRunner.withUserConfiguration(DecoderConfig.class).run(context -> {
            assertThat(context).hasSingleBean(JwtServerInterceptor.class);
            String name = context.getBeanNamesForType(JwtServerInterceptor.class)[0];
            assertThat(context.getBeanFactory().findAnnotationOnBean(name, GlobalServerInterceptor.class))
                    .isNotNull();
        });
    }

    @Test
    void whenAuthDisabled_thenNoJwtInterceptorEvenWithDecoder() {
        contextRunner.withUserConfiguration(DecoderConfig.class)
                .withPropertyValues("app.infra.grpc.auth.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(JwtServerInterceptor.class));
    }

    @Test
    void interceptorOrder_isMdcThenErrorsThenJwt() {
        assertThat(GrpcAutoConfiguration.MDC_INTERCEPTOR_ORDER)
                .isLessThan(GrpcAutoConfiguration.ERROR_INTERCEPTOR_ORDER);
        assertThat(GrpcAutoConfiguration.ERROR_INTERCEPTOR_ORDER)
                .isLessThan(GrpcAutoConfiguration.JWT_INTERCEPTOR_ORDER);
    }

    @Test
    void whenDefaults_thenErrorIdempotencyAndClientBeansPresent() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(ErrorMappingServerInterceptor.class);
            assertThat(context).hasSingleBean(IdempotencyKeyServerInterceptor.class);
            assertThat(context).hasSingleBean(GrpcClientInterceptor.class);
            assertThat(context).hasSingleBean(GrpcChannelRegistry.class);
            String name = context.getBeanNamesForType(GrpcClientInterceptor.class)[0];
            assertThat(context.getBeanFactory().findAnnotationOnBean(name, GlobalClientInterceptor.class))
                    .isNotNull();
        });
    }

    @Test
    void whenEachPieceDisabled_thenItsBeanIsAbsent() {
        contextRunner.withPropertyValues("app.infra.grpc.errors.enabled=false",
                        "app.infra.grpc.idempotency-enabled=false", "app.infra.grpc.client.enabled=false")
                .run(context -> {
                    assertThat(context).doesNotHaveBean(ErrorMappingServerInterceptor.class);
                    assertThat(context).doesNotHaveBean(IdempotencyKeyServerInterceptor.class);
                    assertThat(context).doesNotHaveBean(GrpcClientInterceptor.class);
                    assertThat(context).doesNotHaveBean(GrpcChannelRegistry.class);
                });
    }

    @Test
    void properties_whenBound_thenScopesPublicMethodsAndChannelsLoaded() {
        contextRunner.withPropertyValues(
                "app.infra.grpc.auth.public-methods=a.B/*",
                "app.infra.grpc.auth.required-scopes[orders.Orders]=orders:read,orders:write",
                "app.infra.grpc.client.default-deadline=5s",
                "app.infra.grpc.client.channels.pagos.address=pagos:9090",
                "app.infra.grpc.client.channels.pagos.plaintext=true",
                "app.infra.grpc.client.channels.pagos.retry.enabled=true").run(context -> {
            var props = context.getBean(GrpcPlatformProperties.class);
            assertThat(props.auth().publicMethods()).containsExactly("a.B/*");
            assertThat(props.auth().requiredScopes().get("orders.Orders"))
                    .containsExactly("orders:read", "orders:write");
            assertThat(props.client().defaultDeadline()).isEqualTo(Duration.ofSeconds(5));
            var pagos = props.client().channels().get("pagos");
            assertThat(pagos.address()).isEqualTo("pagos:9090");
            assertThat(pagos.plaintext()).isTrue();
            assertThat(pagos.retry().enabled()).isTrue();
            assertThat(pagos.retry().maxAttempts()).isEqualTo(3);
        });
    }

    @Configuration
    static class DecoderConfig {
        @Bean
        org.springframework.security.oauth2.jwt.JwtDecoder jwtDecoder() {
            return Jwts.decoder();
        }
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
