package com.nacionservicios.emv.grpc.autoconfigure;

import com.nacionservicios.emv.errorhandling.domain.BaseDomainException;
import com.nacionservicios.emv.grpc.client.GrpcChannelRegistry;
import com.nacionservicios.emv.grpc.client.GrpcClientInterceptor;
import com.nacionservicios.emv.grpc.client.GrpcTokenSupplier;
import com.nacionservicios.emv.grpc.error.DomainErrorMapping;
import com.nacionservicios.emv.grpc.error.ErrorHandlingDomainErrorMapping;
import com.nacionservicios.emv.grpc.error.ErrorMappingServerInterceptor;
import com.nacionservicios.emv.grpc.interceptor.IdempotencyKeyServerInterceptor;
import com.nacionservicios.emv.grpc.interceptor.MdcPropagatingServerInterceptor;
import com.nacionservicios.emv.grpc.security.JwtServerInterceptor;
import io.grpc.ClientInterceptor;
import io.grpc.ManagedChannelBuilder;
import io.grpc.ServerInterceptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.grpc.client.GlobalClientInterceptor;
import org.springframework.grpc.server.GlobalServerInterceptor;
import org.springframework.security.oauth2.jwt.JwtDecoder;

/**
 * Autoconfiguración gRPC. Cada interceptor de servidor es un {@code @GlobalServerInterceptor}: la
 * autoconfiguración nativa de Boot los aplica a todos los servicios en el orden de {@code @Order}.
 * Cada pieza se apaga con su propiedad bajo {@code app.infra.grpc}.
 */
@AutoConfiguration(
        afterName = {
                "org.springframework.boot.grpc.server.autoconfigure.GrpcServerAutoConfiguration",
                "com.nacionservicios.emv.security.autoconfigure.SecurityAutoConfiguration",
                "org.springframework.boot.security.oauth2.server.resource.autoconfigure.OAuth2ResourceServerAutoConfiguration"
        })
@EnableConfigurationProperties(GrpcPlatformProperties.class)
@ConditionalOnClass(ServerInterceptor.class)
@ConditionalOnProperty(prefix = "app.infra.grpc", name = "enabled", matchIfMissing = true)
public class GrpcAutoConfiguration {

    /** Por delante del ObservationGrpcServerInterceptor de Boot, que usa {@code @Order(0)}. */
    public static final int MDC_INTERCEPTOR_ORDER = -100;
    public static final int ERROR_INTERCEPTOR_ORDER = -90;
    public static final int JWT_INTERCEPTOR_ORDER = -80;
    public static final int IDEMPOTENCY_INTERCEPTOR_ORDER = -70;

    @Bean
    @Order(MDC_INTERCEPTOR_ORDER)
    @GlobalServerInterceptor
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "app.infra.grpc", name = "mdc-propagation-enabled", matchIfMissing = true)
    public MdcPropagatingServerInterceptor mdcPropagatingServerInterceptor() {
        return new MdcPropagatingServerInterceptor();
    }

    @Bean
    @Order(IDEMPOTENCY_INTERCEPTOR_ORDER)
    @GlobalServerInterceptor
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "app.infra.grpc", name = "idempotency-enabled", matchIfMissing = true)
    public IdempotencyKeyServerInterceptor idempotencyKeyServerInterceptor() {
        return new IdempotencyKeyServerInterceptor();
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass({com.google.rpc.ErrorInfo.class, io.grpc.protobuf.StatusProto.class})
    @ConditionalOnProperty(prefix = "app.infra.grpc.errors", name = "enabled", matchIfMissing = true)
    static class ErrorMappingConfiguration {

        @Bean
        @ConditionalOnMissingBean
        @ConditionalOnClass(BaseDomainException.class)
        ErrorHandlingDomainErrorMapping errorHandlingDomainErrorMapping() {
            return new ErrorHandlingDomainErrorMapping();
        }

        @Bean
        @Order(ERROR_INTERCEPTOR_ORDER)
        @GlobalServerInterceptor
        @ConditionalOnMissingBean
        ErrorMappingServerInterceptor errorMappingServerInterceptor(
                ObjectProvider<DomainErrorMapping> mappings, GrpcPlatformProperties properties) {
            return new ErrorMappingServerInterceptor(mappings.orderedStream().toList(), properties.errors().domain());
        }
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(JwtDecoder.class)
    @ConditionalOnBean(JwtDecoder.class)
    @ConditionalOnProperty(prefix = "app.infra.grpc.auth", name = "enabled", matchIfMissing = true)
    static class JwtAuthConfiguration {

        @Bean
        @Order(JWT_INTERCEPTOR_ORDER)
        @GlobalServerInterceptor
        @ConditionalOnMissingBean
        JwtServerInterceptor jwtServerInterceptor(JwtDecoder decoder, GrpcPlatformProperties properties) {
            return new JwtServerInterceptor(decoder, properties.auth().publicMethods(),
                    properties.auth().requiredScopes());
        }
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(ClientInterceptor.class)
    @ConditionalOnProperty(prefix = "app.infra.grpc.client", name = "enabled", matchIfMissing = true)
    static class ClientConfiguration {

        @Bean
        @GlobalClientInterceptor
        @ConditionalOnMissingBean
        GrpcClientInterceptor grpcClientInterceptor(
                GrpcPlatformProperties properties, ObjectProvider<GrpcTokenSupplier> tokenSupplier) {
            return new GrpcClientInterceptor(tokenSupplier.getIfAvailable(), properties.client().defaultDeadline());
        }

        @Bean
        @ConditionalOnMissingBean
        @ConditionalOnClass(ManagedChannelBuilder.class)
        GrpcChannelRegistry grpcChannelRegistry(
                GrpcPlatformProperties properties, ObjectProvider<GrpcTokenSupplier> tokenSupplier) {
            return new GrpcChannelRegistry(properties.client(), tokenSupplier.getIfAvailable());
        }
    }
}
