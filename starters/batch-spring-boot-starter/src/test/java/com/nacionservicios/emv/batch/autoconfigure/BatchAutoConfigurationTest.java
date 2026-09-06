package com.nacionservicios.emv.batch.autoconfigure;

import net.javacrumbs.shedlock.core.LockProvider;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class BatchAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(BatchAutoConfiguration.class));

    @Test
    void whenBatchStarter_thenRegistersProperties() {
        contextRunner.run(context -> {
            assertThat(context)
                    .hasSingleBean(BatchPlatformProperties.class);
            BatchPlatformProperties props = context.getBean(BatchPlatformProperties.class);
            assertThat(props.enabled()).isTrue();
            assertThat(props.distributedLock().enabled()).isTrue();
            assertThat(props.distributedLock().defaultLockAtMostFor()).isEqualTo(Duration.ofMinutes(30));
        });
    }

    @Test
    void whenDisabledByProperty_thenNoProperties() {
        contextRunner
                .withPropertyValues("app.infra.batch.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(BatchPlatformProperties.class));
    }

    @Test
    void whenLockProviderPresent_thenRegistersSchedulerLockConfiguration() {
        contextRunner
                .withUserConfiguration(MockLockProviderConfig.class)
                .run(context -> {
                    assertThat(context).hasBean("batchSchedulerLockConfiguration");
                    BatchPlatformProperties props = context.getBean(BatchPlatformProperties.class);
                    assertThat(props.distributedLock().defaultLockAtMostFor()).isEqualTo(Duration.ofMinutes(30));
                });
    }

    @Test
    void whenCustomLockAtMostFor_thenUsesThat() {
        contextRunner
                .withPropertyValues("app.infra.batch.distributed-lock.default-lock-at-most-for=PT1H")
                .run(context -> {
                    BatchPlatformProperties props = context.getBean(BatchPlatformProperties.class);
                    assertThat(props.distributedLock().defaultLockAtMostFor()).isEqualTo(Duration.ofHours(1));
                });
    }

    @Test
    void whenNoLockProvider_thenNoSchedulerLockConfiguration() {
        contextRunner
                .run(context -> assertThat(context).doesNotHaveBean("batchSchedulerLockConfiguration"));
    }

    @Configuration
    static class MockLockProviderConfig {
        @Bean
        public LockProvider lockProvider() {
            return lockConfiguration -> null;  // Mock simple: retorna null (no lock real)
        }
    }
}
