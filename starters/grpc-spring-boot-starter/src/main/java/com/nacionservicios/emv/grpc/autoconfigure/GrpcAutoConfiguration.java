package com.nacionservicios.emv.grpc.autoconfigure;

import com.nacionservicios.emv.grpc.interceptor.MdcPropagatingServerInterceptor;
import io.grpc.ServerInterceptor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * Autoconfiguration para el servidor gRPC con propagación de correlation-id
 * desde metadata.
 *
 * <p>Registra un {@link MdcPropagatingServerInterceptor} que:
 * 1. Lee el metadata {@code x-request-id} del request gRPC.
 * 2. Lo pone en el MDC bajo la clave CORRELATION_ID del core starter.
 *
 * <p>El starter es inerte si {@code io.grpc.ServerInterceptor} no está en el
 * classpath (condicional {@code @ConditionalOnClass(ServerInterceptor.class)}).
 * Si el consumidor proporciona su propio interceptor, el bean default no se
 * registra ({@code @ConditionalOnMissingBean}).
 *
 * <p>Nota: El consumidor es responsable de agregar el interceptor al servidor
 * gRPC (e.g., en su propia configuración de gRPC).
 */
@AutoConfiguration
@EnableConfigurationProperties(GrpcPlatformProperties.class)
@ConditionalOnClass(ServerInterceptor.class)
@ConditionalOnProperty(prefix = "app.infra.grpc", name = "enabled", matchIfMissing = true)
public class GrpcAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public MdcPropagatingServerInterceptor mdcPropagatingServerInterceptor(
            GrpcPlatformProperties properties) {
        return new MdcPropagatingServerInterceptor();
    }
}
