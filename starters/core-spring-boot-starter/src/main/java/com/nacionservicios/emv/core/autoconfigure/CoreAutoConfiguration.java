package com.nacionservicios.emv.core.autoconfigure;

import com.nacionservicios.emv.core.idempotency.IdempotencyStore;
import com.nacionservicios.emv.core.idempotency.InMemoryIdempotencyStore;
import com.nacionservicios.emv.core.idempotency.InMemoryIdempotentRequestStore;
import com.nacionservicios.emv.core.idempotency.IdempotentExecutor;
import com.nacionservicios.emv.core.idempotency.IdempotentRequestStore;
import com.nacionservicios.emv.core.lifecycle.GracefulShutdownLifecycle;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * Punto de entrada del starter base. Cumple el contrato de starter completo:
 * {@code @ConditionalOnClass} por bean, {@code @ConditionalOnMissingBean} en
 * todos los {@code @Bean}, y prefijo unificado {@code app.infra.core}.
 *
 * <p>El filtro de MDC vive en {@link MdcWebAutoConfiguration}, registrado por
 * separado en {@code AutoConfiguration.imports} — así un worker sin servlet
 * container (Kafka, batch) sigue teniendo idempotencia y graceful shutdown
 * sin cargar nada de {@code jakarta.servlet}.
 */
@AutoConfiguration
@EnableConfigurationProperties(CoreProperties.class)
@ConditionalOnProperty(prefix = "app.infra.core", name = "enabled", matchIfMissing = true)
public class CoreAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(IdempotencyStore.class)
    @ConditionalOnProperty(prefix = "app.infra.core.idempotency", name = "enabled", matchIfMissing = true)
    public IdempotencyStore idempotencyStore() {
        return new InMemoryIdempotencyStore();
    }

    @Bean
    @ConditionalOnMissingBean(IdempotentRequestStore.class)
    @ConditionalOnProperty(prefix = "app.infra.core.idempotency", name = "enabled", matchIfMissing = true)
    public IdempotentRequestStore idempotentRequestStore() {
        return new InMemoryIdempotentRequestStore();
    }

    @Bean
    @ConditionalOnMissingBean(IdempotentExecutor.class)
    @ConditionalOnProperty(prefix = "app.infra.core.idempotency", name = "enabled", matchIfMissing = true)
    public IdempotentExecutor idempotentExecutor(IdempotentRequestStore store) {
        return new IdempotentExecutor(store);
    }

    @Bean
    @ConditionalOnMissingBean(GracefulShutdownLifecycle.class)
    @ConditionalOnProperty(prefix = "app.infra.core.shutdown", name = "enabled", matchIfMissing = true)
    public GracefulShutdownLifecycle gracefulShutdownLifecycle() {
        return new GracefulShutdownLifecycle();
    }
}
