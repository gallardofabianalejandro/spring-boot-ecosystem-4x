package com.nacionservicios.emv.core.autoconfigure;

import com.nacionservicios.emv.core.idempotency.IdempotencyStore;
import com.nacionservicios.emv.core.idempotency.InMemoryIdempotencyStore;
import com.nacionservicios.emv.core.lifecycle.GracefulShutdownLifecycle;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Cubre los tres escenarios exigidos por el contrato de starter (punto 9):
 * bean presente, bean ausente con {@code enabled=false}, y
 * {@code @ConditionalOnMissingBean} respetando el bean del usuario. Ninguno
 * de los tres starters 3.x actuales tiene este test.
 */
class CoreAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(CoreAutoConfiguration.class));

    @Test
    void idempotencyStore_whenEnabled_thenRegistersDefaultBean() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(IdempotencyStore.class);
            assertThat(context.getBean(IdempotencyStore.class)).isInstanceOf(InMemoryIdempotencyStore.class);
        });
    }

    @Test
    void idempotentExecutor_whenEnabled_thenRegistersInMemoryRequestStoreAndExecutor() {
        contextRunner.run(context -> {
            assertThat(context.getBean(com.nacionservicios.emv.core.idempotency.IdempotentRequestStore.class))
                    .isInstanceOf(com.nacionservicios.emv.core.idempotency.InMemoryIdempotentRequestStore.class);
            assertThat(context).hasSingleBean(com.nacionservicios.emv.core.idempotency.IdempotentExecutor.class);
        });
    }

    @Test
    void idempotencyStore_whenDisabledByProperty_thenNoBean() {
        contextRunner
                .withPropertyValues("app.infra.core.idempotency.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(IdempotencyStore.class));
    }

    @Test
    void idempotencyStore_whenUserBeanPresent_thenBacksOff() {
        contextRunner
                .withUserConfiguration(CustomIdempotencyStoreConfig.class)
                .run(context -> {
                    assertThat(context).hasSingleBean(IdempotencyStore.class);
                    assertThat(context.getBean(IdempotencyStore.class))
                            .isInstanceOf(NoOpIdempotencyStore.class);
                });
    }

    @Test
    void core_whenGloballyDisabled_thenNoBeansAtAll() {
        contextRunner
                .withPropertyValues("app.infra.core.enabled=false")
                .run(context -> {
                    assertThat(context).doesNotHaveBean(IdempotencyStore.class);
                    assertThat(context).doesNotHaveBean(GracefulShutdownLifecycle.class);
                });
    }

    @Test
    void idempotencyKeyGenerator_isDeterministic() {
        String first = com.nacionservicios.emv.core.idempotency.IdempotencyKeyGenerator.of("proc-1", "2026-09-06");
        String second = com.nacionservicios.emv.core.idempotency.IdempotencyKeyGenerator.of("proc-1", "2026-09-06");
        assertThat(first).isEqualTo(second);
    }

    @Test
    void inMemoryIdempotencyStore_secondAcquireWithinTtl_returnsFalse() {
        InMemoryIdempotencyStore store = new InMemoryIdempotencyStore();
        assertThat(store.tryAcquire("k1", Duration.ofMinutes(1))).isTrue();
        assertThat(store.tryAcquire("k1", Duration.ofMinutes(1))).isFalse();
        store.release("k1");
        assertThat(store.tryAcquire("k1", Duration.ofMinutes(1))).isTrue();
    }

    @Configuration
    static class CustomIdempotencyStoreConfig {
        @Bean
        IdempotencyStore idempotencyStore() {
            return new NoOpIdempotencyStore();
        }
    }

    /** Test double distinto de {@link InMemoryIdempotencyStore}, solo para probar el back-off. */
    static class NoOpIdempotencyStore implements IdempotencyStore {
        @Override
        public boolean tryAcquire(String idempotencyKey, Duration ttl) {
            return true;
        }

        @Override
        public void markCompleted(String idempotencyKey) {
        }

        @Override
        public void release(String idempotencyKey) {
        }

        @Override
        public Optional<IdempotencyStatus> statusOf(String idempotencyKey) {
            return Optional.empty();
        }
    }
}
