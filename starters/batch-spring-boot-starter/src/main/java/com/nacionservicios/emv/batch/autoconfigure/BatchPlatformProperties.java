package com.nacionservicios.emv.batch.autoconfigure;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.NestedConfigurationProperty;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * Propiedades de configuración para Spring Batch + ShedLock.
 *
 * Prefijo: {@code app.infra.batch}. Record con {@code @DefaultValue} del binder.
 * {@code distributedLock.defaultLockAtMostFor} default a PT30M (30 minutos).
 */
@ConfigurationProperties(prefix = "app.infra.batch")
public record BatchPlatformProperties(
        @DefaultValue("true") boolean enabled,
        @NestedConfigurationProperty @DefaultValue DistributedLockConfig distributedLock
) {

    public BatchPlatformProperties {
        if (distributedLock == null) {
            distributedLock = new DistributedLockConfig(true, Duration.ofMinutes(30));
        }
    }

    public record DistributedLockConfig(
            @DefaultValue("true") boolean enabled,
            @DefaultValue("PT30M") Duration defaultLockAtMostFor
    ) {
    }
}
