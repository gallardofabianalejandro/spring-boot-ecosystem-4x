package com.nacionservicios.emv.grpc.autoconfigure;

import com.nacionservicios.emv.grpc.interceptor.MdcPropagatingServerInterceptor;
import io.grpc.ServerInterceptor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.core.annotation.Order;
import org.springframework.grpc.server.GlobalServerInterceptor;

/**
 * Autoconfiguration para el servidor gRPC con propagación de correlation-id
 * desde metadata.
 *
 * <p>Registra un {@link MdcPropagatingServerInterceptor} anotado con
 * {@code @GlobalServerInterceptor}: la auto-configuración nativa de gRPC de Boot 4.1
 * ({@code DefaultGrpcServiceConfigurer}) descubre los beans {@link ServerInterceptor}
 * con esa anotación y los aplica a todos los servicios, sin intervención del
 * consumidor. Mismo mecanismo que usa Boot para su propio
 * {@code ObservationGrpcServerInterceptor}.
 *
 * <p>{@link #MDC_INTERCEPTOR_ORDER} lo deja por delante del interceptor de
 * observación de Boot ({@code @Order(0)}): el correlation-id queda en el MDC antes
 * de que se abra el scope de la observación.
 *
 * <p>El starter es inerte sin {@code io.grpc.ServerInterceptor} en el classpath. Si
 * Spring gRPC no está presente, el bean se registra igual y el consumidor lo cablea
 * a mano en su servidor gRPC (la anotación queda inerte).
 */
@AutoConfiguration(
        afterName = "org.springframework.boot.grpc.server.autoconfigure.GrpcServerAutoConfiguration")
@EnableConfigurationProperties(GrpcPlatformProperties.class)
@ConditionalOnClass(ServerInterceptor.class)
@ConditionalOnProperty(prefix = "app.infra.grpc", name = "enabled", matchIfMissing = true)
public class GrpcAutoConfiguration {

    /** Por delante del ObservationGrpcServerInterceptor de Boot, que usa {@code @Order(0)}. */
    public static final int MDC_INTERCEPTOR_ORDER = -100;

    @Bean
    @Order(MDC_INTERCEPTOR_ORDER)
    @GlobalServerInterceptor
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "app.infra.grpc", name = "mdc-propagation-enabled", matchIfMissing = true)
    public MdcPropagatingServerInterceptor mdcPropagatingServerInterceptor() {
        return new MdcPropagatingServerInterceptor();
    }
}
