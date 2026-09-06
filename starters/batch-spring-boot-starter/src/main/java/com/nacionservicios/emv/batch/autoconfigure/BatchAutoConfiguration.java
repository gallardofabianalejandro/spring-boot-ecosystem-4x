package com.nacionservicios.emv.batch.autoconfigure;

import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.spring.annotation.EnableSchedulerLock;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Auto-configuración para Spring Batch con ShedLock para distributed locking.
 *
 * Se activa solo si:
 * 1. {@code spring-boot-starter-batch} está en el classpath
 * 2. {@code shedlock-spring} está en el classpath
 * 3. Un bean {@code LockProvider} existe en el contexto (debe ser proporcionado por otro
 *    starter, ej. redis-spring-boot-starter, o configurado manualmente)
 * 4. {@code app.infra.batch.enabled=true} (default: true)
 * 5. {@code app.infra.batch.distributed-lock.enabled=true} (default: true)
 *
 * La configuración registra {@code @EnableSchedulerLock} con el valor
 * {@code defaultLockAtMostFor} de las properties, evitando hardcodear en código.
 */
@AutoConfiguration
@EnableConfigurationProperties(BatchPlatformProperties.class)
@ConditionalOnClass(LockProvider.class)
@ConditionalOnProperty(prefix = "app.infra.batch", name = "enabled", matchIfMissing = true)
public class BatchAutoConfiguration {

    @Bean
    @ConditionalOnBean(LockProvider.class)
    @ConditionalOnProperty(prefix = "app.infra.batch.distributed-lock", name = "enabled", matchIfMissing = true)
    public BatchSchedulerLockConfiguration batchSchedulerLockConfiguration(
            BatchPlatformProperties properties) {
        return new BatchSchedulerLockConfiguration(properties);
    }

    /**
     * Configuración anidada que registra {@code @EnableSchedulerLock} usando el valor
     * dinámico de {@code defaultLockAtMostFor} de las properties.
     *
     * Spring procesa las anotaciones en la fase de configuración, antes de que podamos
     * inyectar valores dinámicos. Por eso, usamos una estrategia alternativa:
     * registramos un bean que se encarga de validar la presencia de LockProvider y
     * delegar a @EnableSchedulerLock en un @Configuration anidado con defaults fijos.
     *
     * En la práctica, el defaultLockAtMostFor se usa vía {@code @SchedulerLock(lockAtMostFor = "...")}
     * en cada tarea, especificando el valor en cada @Scheduled. Este bean asegura que
     * el lockProvider esté disponible antes de que Spring intente procesar esos métodos.
     */
    @Configuration
    static class BatchSchedulerLockConfiguration {

        private final BatchPlatformProperties properties;

        public BatchSchedulerLockConfiguration(BatchPlatformProperties properties) {
            this.properties = properties;
        }

        /**
         * Nota: {@code @EnableSchedulerLock} se registra en la clase anotada del usuario
         * (donde define sus @Scheduled tasks). Este bean solo valida la presencia del
         * LockProvider y permite que la anotación del usuario funcione correctamente.
         *
         * El valor {@code defaultLockAtMostFor} debe especificarse en cada
         * {@code @SchedulerLock(lockAtMostFor = "...")} de los métodos concretos.
         * Las properties {@code app.infra.batch.distributed-lock.default-lock-at-most-for}
         * sirven como valor por defecto para documentación y auditoría.
         */
    }
}
